package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.billing.web.OnlineInvoiceService;
import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.orders.ClaimFailure;
import in.medmate.pharmacy_server.orders.CodCollection;
import in.medmate.pharmacy_server.orders.DeliveryHandover;
import in.medmate.pharmacy_server.orders.DeliveryOtp;
import in.medmate.pharmacy_server.orders.OfferCopy;
import in.medmate.pharmacy_server.orders.OrderAssignmentChanged;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.store.OrderOfferStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.RiderRules;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import in.medmate.pharmacy_server.riders.web.RiderWalletService;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushCopy;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class RiderOrderService {

    private static final int PARCEL_PHOTO_MAX = 5 * 1024 * 1024;
    private static final Set<String> PARCEL_TYPES = Set.of("image/jpeg", "image/png");

    private final OrderStore orders;
    private final OrderOfferStore offers;
    private final RiderRideOfferStore rideOffers;
    private final OrderService customerOrders;
    private final RiderLocationIndex locations;
    private final RiderLive live;
    private final DispatchSettings dispatch;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final DocumentStore documents;
    private final CashfreePayments cashfree;
    private final RiderWalletService wallets;
    private final OnlineInvoiceService invoices;

    public RiderOrderService(
            OrderStore orders,
            OrderOfferStore offers,
            RiderRideOfferStore rideOffers,
            OrderService customerOrders,
            RiderLocationIndex locations,
            RiderLive live,
            DispatchSettings dispatch,
            Clock clock,
            ApplicationEventPublisher events,
            DocumentStore documents,
            CashfreePayments cashfree,
            RiderWalletService wallets,
            OnlineInvoiceService invoices) {
        this.orders = orders;
        this.offers = offers;
        this.rideOffers = rideOffers;
        this.customerOrders = customerOrders;
        this.locations = locations;
        this.live = live;
        this.dispatch = dispatch;
        this.clock = clock;
        this.events = events;
        this.documents = documents;
        this.cashfree = cashfree;
        this.wallets = wallets;
        this.invoices = invoices;
    }

    public OrderViews.OrderList list(AccountPrincipal actor) {
        requireRider(actor);
        List<OrderViews.Order> views = new ArrayList<>();
        Instant now = clock.instant();
        RiderFix fix = locations.get(actor.id());
        if (fix != null && RiderLocationRules.fresh(fix.recordedAt(), now) && live.online(actor.id())) {
            Map<UUID, List<OrderStore.Pickup>> pickups = new LinkedHashMap<>();
            for (OrderStore.Pickup pickup : orders.assignablePickups()) {
                pickups.computeIfAbsent(pickup.orderId(), id -> new ArrayList<>())
                        .add(pickup);
            }
            for (OrderStore.OrderRow row : orders.listAssignable()) {
                if (visible(pickups.getOrDefault(row.id(), List.of()), fix)) {
                    views.add(shown(row));
                }
            }
        }
        for (OrderStore.OrderRow row : orders.listForRider(actor.id())) {
            views.add(shown(row));
        }
        return OrderViews.OrderList.of(views);
    }

    private boolean visible(List<OrderStore.Pickup> pickups, RiderFix fix) {
        boolean pinned = false;
        for (OrderStore.Pickup pickup : pickups) {
            if (pickup.latitude() == null || pickup.longitude() == null) {
                continue;
            }
            pinned = true;
            double km = RiderLocationRules.haversineKm(
                    fix.latitude(), fix.longitude(), pickup.latitude(), pickup.longitude());
            if (km <= dispatch.radiusKm()) {
                return true;
            }
        }
        return !pinned;
    }

    public OrderViews.Order read(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        OrderStore.OrderRow row = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (OrderRules.ASSIGNING_RIDER.equals(row.status()) && row.riderAccountId() == null) {
            return shown(row);
        }
        if (actor.id().equals(row.riderAccountId())) {
            return shown(row);
        }
        throw missing();
    }

    @Transactional
    public OrderViews.Order claim(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (!OrderRules.ASSIGNING_RIDER.equals(current.status())) {
            throw conflict("Order cannot be claimed now");
        }
        Instant now = clock.instant();
        try {
            if (orders.claim(orderId, actor.id(), OfferCopy.LOOKING, now) != 1) {
                throw conflict("Order was already claimed");
            }
        } catch (DataIntegrityViolationException exception) {
            if (ClaimFailure.uniqueActiveRider(exception)) {
                throw conflict("Order was already claimed");
            }
            throw exception;
        }
        offers.claim(orderId, now);
        rideOffers.approveIfOffered(actor.id(), orderId, now);
        events.publishEvent(new OrderAssignmentChanged(orderId));
        notifyOrder(current, OrderRules.RIDER_ASSIGNED);
        return shown(orders.find(orderId).orElseThrow());
    }

    @Transactional
    public OrderViews.Order arrived(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (!OrderRules.RIDER_ASSIGNED.equals(current.status()) || !actor.id().equals(current.riderAccountId())) {
            throw conflict("Order cannot move from " + current.status());
        }
        requireNearPharmacy(actor, orderId);
        return advance(actor, orderId, OrderRules.RIDER_ASSIGNED, OrderRules.RIDER_ARRIVED_PHARMACY);
    }

    @Transactional
    public OrderViews.Order onTheWay(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        return advance(actor, orderId, OrderRules.RIDER_ARRIVED_PHARMACY, OrderRules.RIDER_ON_THE_WAY);
    }

    @Transactional
    public OrderViews.Order arrivedCustomer(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (!OrderRules.RIDER_ON_THE_WAY.equals(current.status()) || !actor.id().equals(current.riderAccountId())) {
            throw conflict("Order cannot move from " + current.status());
        }
        requireNearCustomer(actor, current.addressId());
        return advance(actor, orderId, OrderRules.RIDER_ON_THE_WAY, OrderRules.RIDER_ARRIVED_CUSTOMER);
    }

    @Transactional
    public OrderViews.Order photograph(
            AccountPrincipal actor, UUID orderId, String fileName, String contentType, byte[] body) {
        requireRider(actor);
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (!OrderRules.RIDER_ARRIVED_PHARMACY.equals(current.status())
                || !actor.id().equals(current.riderAccountId())) {
            throw conflict("Photograph the sealed parcel at the pharmacy");
        }
        if (body == null || body.length == 0) {
            throw bad("Photo is required");
        }
        String type = RiderRules.media(contentType);
        if (!PARCEL_TYPES.contains(type)) {
            throw bad("File type is not allowed");
        }
        if (body.length > PARCEL_PHOTO_MAX) {
            throw bad("File is too large");
        }
        String objectKey = "app-uploads/medmate-server/orders/" + orderId + "/parcel-photo";
        documents.put(objectKey, type, body);
        orders.saveParcelPhoto(orderId, objectKey, type, parcelName(fileName), clock.instant());
        return shown(orders.find(orderId).orElseThrow(RiderOrderService::missing));
    }

    @Transactional
    public OrderViews.Order confirmDeliveryOtp(AccountPrincipal actor, UUID orderId, String otp) {
        OrderStore.OrderRow current = deliveryOtpOrder(actor, orderId);
        requireDeliveryOtp(current, otp);
        return shown(current);
    }

    @Transactional
    public OrderViews.Order deliver(
            AccountPrincipal actor, UUID orderId, String otp, DeliveryHandover.Receipt handover) {
        OrderStore.OrderRow current = deliveryOtpOrder(actor, orderId);
        requireDeliveryOtp(current, otp);
        String problem = DeliveryHandover.problem(handover);
        if (problem != null) {
            throw bad(problem);
        }
        String due = CodCollection.problem(current.paymentMethod(), current.paymentStatus(), current.payable());
        if (due != null) {
            throw bad(due);
        }
        orders.saveHandover(orderId, handover.receiver(), handover.name(), clock.instant());
        return advance(actor, orderId, OrderRules.RIDER_ARRIVED_CUSTOMER, OrderRules.DELIVERED);
    }

    @Transactional
    public OrderViews.Collection collect(AccountPrincipal actor, UUID orderId) {
        OrderStore.OrderRow current = deliveryOtpOrder(actor, orderId);
        if (!CodCollection.due(current.paymentMethod(), current.paymentStatus(), current.payable())) {
            return new OrderViews.Collection("PAID", null);
        }
        if (current.cashfreeOrderId() != null && "PENDING".equals(current.paymentStatus())) {
            CashfreePayments.GatewayOrder gateway = cashfree.readOrder(current.cashfreeOrderId());
            if (gateway.paid()) {
                customerOrders.settleCollection(
                        gateway.orderId(), gateway.amount() == null ? current.payable() : gateway.amount());
                return new OrderViews.Collection("PAID", null);
            }
            if (!gateway.closed()) {
                String qr = current.upiQr();
                if (qr == null || qr.isBlank()) {
                    qr = cashfree.upiQr(current.paymentSessionId());
                    orders.saveUpiQr(orderId, qr, clock.instant());
                }
                return new OrderViews.Collection("PENDING", qr);
            }
        }
        return openCollection(current);
    }

    private OrderViews.Collection openCollection(OrderStore.OrderRow current) {
        OrderStore.CustomerRef customer = orders.customer(current.accountId())
                .orElseThrow(() -> bad("A 10-digit mobile number is required for online payment"));
        boolean first = current.cashfreeOrderId() == null;
        String cashfreeOrderId = first
                ? current.id() + "-cod"
                : current.id() + "-cod-" + clock.instant().getEpochSecond();
        CashfreePayments.Session session;
        try {
            session = openUpi(customer, current, cashfreeOrderId);
        } catch (ApiProblem problem) {
            if (!first) {
                throw problem;
            }
            cashfreeOrderId = current.id() + "-cod-" + clock.instant().getEpochSecond();
            session = openUpi(customer, current, cashfreeOrderId);
        }
        String qr = cashfree.upiQr(session.paymentSessionId());
        Instant now = clock.instant();
        orders.attachSession(current.id(), session.orderId(), session.paymentSessionId(), now);
        orders.saveUpiQr(current.id(), qr, now);
        return new OrderViews.Collection("PENDING", qr);
    }

    private CashfreePayments.Session openUpi(
            OrderStore.CustomerRef customer, OrderStore.OrderRow current, String cashfreeOrderId) {
        return cashfree.openOrder(
                cashfreeOrderId,
                cashfreeOrderId,
                current.payable(),
                "UPI",
                customer.accountId(),
                customer.phone(),
                customer.displayName());
    }

    private OrderStore.OrderRow deliveryOtpOrder(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (!OrderRules.RIDER_ARRIVED_CUSTOMER.equals(current.status())
                || !actor.id().equals(current.riderAccountId())) {
            throw conflict("Order cannot move from " + current.status());
        }
        return current;
    }

    private void requireDeliveryOtp(OrderStore.OrderRow current, String otp) {
        String format = DeliveryOtp.problem(otp);
        if (format != null) {
            throw bad(format);
        }
        if (orders.deliveryOtpAttempts(current.id()) >= DeliveryOtp.MAX_ATTEMPTS) {
            throw bad(DeliveryOtp.LOCKED);
        }
        if (!DeliveryOtp.matches(current.deliveryOtp(), otp)) {
            int attempts = orders.noteWrongDeliveryOtp(current.id());
            throw bad(attempts >= DeliveryOtp.MAX_ATTEMPTS ? DeliveryOtp.LOCKED : DeliveryOtp.INCORRECT);
        }
    }

    private OrderViews.Order advance(AccountPrincipal actor, UUID orderId, String from, String to) {
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (!from.equals(current.status()) || !actor.id().equals(current.riderAccountId())) {
            throw conflict("Order cannot move from " + current.status());
        }
        if (orders.advanceForRider(orderId, actor.id(), from, to, clock.instant()) != 1) {
            throw conflict("Order status has changed");
        }
        if (OrderRules.DELIVERED.equals(to)) {
            invoices.markPaidForOrder(orderId);
            orders.riderEarn(orderId).ifPresent(earn -> wallets.creditEarn(actor.id(), orderId, earn));
        }
        notifyOrder(current, to);
        events.publishEvent(new OrderAssignmentChanged(orderId));
        return shown(orders.find(orderId).orElseThrow());
    }

    private OrderViews.Order shown(OrderStore.OrderRow row) {
        return customerOrders.read(row.id(), row).withoutDeliveryOtp();
    }

    private void requireNearPharmacy(AccountPrincipal actor, UUID orderId) {
        RiderFix fix = locations.get(actor.id());
        if (fix == null || !RiderLocationRules.fresh(fix.recordedAt(), clock.instant())) {
            throw conflict("Send your current location within 100 metres of the pharmacy");
        }
        for (OrderStore.Geo pin : orders.orderPins(orderId)) {
            if (OrderRules.atPharmacy(fix.latitude(), fix.longitude(), pin.latitude(), pin.longitude())) {
                return;
            }
        }
        throw conflict("You must be within 100 metres of the pharmacy");
    }

    private void requireNearCustomer(AccountPrincipal actor, UUID addressId) {
        RiderFix fix = locations.get(actor.id());
        if (fix == null || !RiderLocationRules.fresh(fix.recordedAt(), clock.instant())) {
            throw conflict("Send your current location within 100 metres of the customer");
        }
        OrderStore.Geo pin = orders.addressPin(addressId).orElse(null);
        if (pin != null && OrderRules.atCustomer(fix.latitude(), fix.longitude(), pin.latitude(), pin.longitude())) {
            return;
        }
        throw conflict("You must be within 100 metres of the customer");
    }

    private static void requireRider(AccountPrincipal actor) {
        if (actor == null || actor.disabled() || actor.accountType() != AccountType.RIDER) {
            throw forbidden();
        }
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Order was not found");
    }

    private static ApiProblem forbidden() {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static String parcelName(String raw) {
        String fallback = "parcel.jpg";
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String base = raw.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        String name = (slash >= 0 ? base.substring(slash + 1) : base).trim();
        if (name.isBlank()) {
            return fallback;
        }
        return name.length() > 120 ? name.substring(0, 120) : name;
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }

    private void notifyOrder(OrderStore.OrderRow current, String next) {
        for (PushNotice notice :
                PushCopy.orderStatus(current.status(), next, current.accountId(), current.id(), null)) {
            events.publishEvent(notice);
        }
    }
}
