package in.medmate.pharmacy_server.orders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.billing.OnlineInvoiceRules;
import in.medmate.pharmacy_server.billing.web.OnlineInvoiceService;
import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.orders.AdminOrderRules;
import in.medmate.pharmacy_server.orders.OfferCopy;
import in.medmate.pharmacy_server.orders.OfferDue;
import in.medmate.pharmacy_server.orders.OrderAssignmentChanged;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.store.OrderOfferStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushCopy;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import in.medmate.pharmacy_server.shared.web.PageQuery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class StaffOrderService {

    private final OrderStore orders;
    private final OrderService customerOrders;
    private final DocumentStore documents;
    private final OnlineInvoiceService invoices;
    private final OrderOfferStore offers;
    private final DispatchSettings dispatch;
    private final java.time.Clock clock;
    private final ApplicationEventPublisher events;

    public StaffOrderService(
            OrderStore orders,
            OrderService customerOrders,
            DocumentStore documents,
            OnlineInvoiceService invoices,
            OrderOfferStore offers,
            DispatchSettings dispatch,
            java.time.Clock clock,
            ApplicationEventPublisher events) {
        this.orders = orders;
        this.customerOrders = customerOrders;
        this.documents = documents;
        this.invoices = invoices;
        this.offers = offers;
        this.dispatch = dispatch;
        this.clock = clock;
        this.events = events;
    }

    public OrderViews.OrderList adminList(AccountPrincipal actor, String filter) {
        requireAdminReviewer(actor);
        return OrderViews.OrderList.of(views(orders.listByStatuses(adminStatuses(filter))));
    }

    public OrderViews.Order adminRead(AccountPrincipal actor, UUID orderId) {
        requireAdminReviewer(actor);
        OrderStore.OrderRow row = orders.find(orderId).orElseThrow(StaffOrderService::missing);
        requireRxOrder(row.id());
        return customerOrders.read(orderId, row);
    }

    public AdminOrderViews.ListResponse adminOrders(
            AccountPrincipal actor,
            PageQuery page,
            String q,
            String status,
            String paymentStatus,
            String paymentMethod,
            String deliveryType,
            String prescription,
            String from,
            String to,
            String sort) {
        requireAdminViewer(actor);
        AdminOrderRules.Parsed parsed = AdminOrderRules.parse(
                q, status, paymentStatus, paymentMethod, deliveryType, prescription, from, to, sort);
        if (parsed.problem() != null) {
            throw bad(parsed.problem());
        }
        OrderStore.AdminFilter filter = OrderStore.AdminFilter.from(parsed.filter());
        long total = orders.countForAdmin(filter);
        List<AdminOrderViews.Summary> rows = orders.listForAdmin(filter, page.size(), page.offset()).stream()
                .map(StaffOrderService::summary)
                .toList();
        Map<String, Long> counts = orders.statusCountsForAdmin(filter);
        return new AdminOrderViews.ListResponse(rows, page.page(), page.size(), total, counts);
    }

    public AdminOrderViews.Detail adminOrder(AccountPrincipal actor, UUID orderId) {
        requireAdminViewer(actor);
        OrderStore.OrderRow row = orders.find(orderId).orElseThrow(StaffOrderService::missing);
        OrderViews.Order order = withoutPaymentSession(customerOrders.read(orderId, row));
        AdminOrderViews.Rider rider = null;
        if (row.riderAccountId() != null) {
            OrderStore.CustomerRef ref = orders.customer(row.riderAccountId()).orElse(null);
            if (ref != null) {
                rider = new AdminOrderViews.Rider(ref.accountId(), ref.phone(), ref.displayName());
            } else {
                rider = new AdminOrderViews.Rider(row.riderAccountId(), null, null);
            }
        }
        List<AdminOrderViews.LinkedBill> bills = orders.billsForOrder(orderId).stream()
                .map(bill -> new AdminOrderViews.LinkedBill(
                        bill.pharmacyId(), bill.number(), money(bill.payable()), bill.soldAt()))
                .toList();
        OrderStore.ParcelPhoto stored = orders.parcelPhoto(orderId).orElse(null);
        AdminOrderViews.ParcelPhoto parcelPhoto =
                stored == null ? null : new AdminOrderViews.ParcelPhoto(stored.fileName(), stored.contentType());
        return new AdminOrderViews.Detail(order, rider, bills, parcelPhoto);
    }

    public DocumentStore.Stored adminParcelPhoto(AccountPrincipal actor, UUID orderId) {
        requireAdminViewer(actor);
        OrderStore.ParcelPhoto row = orders.parcelPhoto(orderId).orElseThrow(StaffOrderService::missingPhoto);
        return documents.get(row.objectKey()).orElseThrow(StaffOrderService::missingPhoto);
    }

    @Transactional
    public OrderViews.Order adminDecide(AccountPrincipal actor, UUID orderId, JsonNode body) {
        requireAdminReviewer(actor);
        return decide(
                orderId, body, OrderRules.PRESCRIPTION_PENDING, OrderRules.CONFIRMATION_PENDING, this::requireRxOrder);
    }

    public DocumentStore.Stored adminFile(AccountPrincipal actor, UUID orderId) {
        requireAdminReviewer(actor);
        return openFile(orderId);
    }

    public OrderViews.OrderList onlineOrders(AccountPrincipal actor) {
        requirePharmacy(actor, OrderRules.ONLINE_ORDERS_READ);
        return OrderViews.OrderList.of(
                views(orders.listForPharmacy(actor.pharmacyId(), List.of(OrderRules.CONFIRMATION_PENDING))).stream()
                        .map(OrderViews.Order::withoutDeliveryOtp)
                        .toList());
    }

    public OrderViews.Order onlineOrderRead(AccountPrincipal actor, UUID orderId) {
        requirePharmacy(actor, OrderRules.ONLINE_ORDERS_READ);
        return pharmacyRead(actor, orderId);
    }

    @Transactional
    public OrderViews.Order onlineOrderDecide(AccountPrincipal actor, UUID orderId, JsonNode body) {
        requirePharmacy(actor, OrderRules.ONLINE_ORDERS_DECIDE);
        requirePharmacyOwns(actor, orderId);
        OrderRules.Decision decision = OrderRules.decision(body);
        if (decision.problem() != null) {
            throw bad(decision.problem());
        }
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(StaffOrderService::missing);
        if (!OrderRules.CONFIRMATION_PENDING.equals(current.status())) {
            throw conflict("Order cannot move from " + current.status());
        }
        if ("approve".equals(decision.kind())) {
            invoice(actor.pharmacyId(), current);
            if (orders.advance(
                            orderId, OrderRules.CONFIRMATION_PENDING, OrderRules.ASSIGNING_RIDER, null, clock.instant())
                    != 1) {
                throw conflict("Order status has changed");
            }
            notifyOrder(current, OrderRules.ASSIGNING_RIDER, null);
            events.publishEvent(new OrderAssignmentChanged(orderId));
            openOffer(actor.pharmacyId(), current);
        } else {
            if (orders.advance(
                            orderId,
                            OrderRules.CONFIRMATION_PENDING,
                            OrderRules.CANCELLED,
                            decision.reason(),
                            clock.instant())
                    != 1) {
                throw conflict("Order status has changed");
            }
            customerOrders.refundPrepaid(current);
            notifyOrder(current, OrderRules.CANCELLED, decision.reason());
            events.publishEvent(new OrderAssignmentChanged(orderId));
        }
        return customerOrders.read(orderId, orders.find(orderId).orElseThrow()).withoutDeliveryOtp();
    }

    private void openOffer(UUID pharmacyId, OrderStore.OrderRow current) {
        java.time.Instant now = clock.instant();
        OrderStore.Geo pin = orders.pharmacyPin(pharmacyId).orElse(null);
        if (pin == null || pin.latitude() == null || pin.longitude() == null) {
            offers.insertNoPin(current.id(), now);
            orders.setLookingIfNull(current.id(), OfferCopy.LOOKING, now);
            events.publishEvent(OfferCopy.stillLooking(current.accountId(), current.id()));
            return;
        }
        offers.insertOpen(current.id(), dispatch.radiusKm(), now);
        events.publishEvent(new OfferDue(current.id()));
    }

    private void invoice(UUID pharmacyId, OrderStore.OrderRow order) {
        OrderStore.PharmacyRow pharmacyShare = null;
        for (OrderStore.PharmacyRow row : orders.pharmacies(order.id())) {
            if (pharmacyId.equals(row.pharmacyId())) {
                pharmacyShare = row;
                break;
            }
        }
        if (pharmacyShare == null) {
            throw missing();
        }
        List<OnlineInvoiceService.Line> lines = new ArrayList<>();
        for (OrderStore.LineRow line : orders.lines(order.id())) {
            if (!pharmacyId.equals(line.pharmacyId())) {
                continue;
            }
            lines.add(new OnlineInvoiceService.Line(line.productId(), line.name(), line.qty(), line.unitPrice()));
        }
        if (lines.isEmpty()) {
            throw bad("A line is required");
        }
        OrderStore.CustomerRef customer = orders.customer(order.accountId()).orElse(null);
        OrderViews.Order view = customerOrders.read(order.id(), order);
        String patientName = null;
        String patientPhone = null;
        if (customer != null) {
            patientName = customer.displayName();
            patientPhone = customer.phone();
        }
        if (view.address() != null) {
            if (patientName == null || patientName.isBlank()) {
                patientName = view.address().receiverName();
            }
            if (patientPhone == null || patientPhone.isBlank()) {
                patientPhone = view.address().receiverPhone();
            }
        }
        invoices.create(new OnlineInvoiceService.Request(
                pharmacyId,
                order.id(),
                patientName,
                patientPhone,
                order.paymentMethod(),
                pharmacyShare.merchandise(),
                pharmacyShare.discount(),
                OnlineInvoiceRules.invoicePayable(
                        pharmacyShare.payable(), pharmacyShare.merchandise(), order.merchandise(), orderFees(order)),
                lines));
    }

    private static BigDecimal orderFees(OrderStore.OrderRow order) {
        return order.taxTotal()
                .add(order.platformFee())
                .add(order.handlingFee())
                .add(order.codFee())
                .add(order.instantFee());
    }

    private OrderViews.Order pharmacyRead(AccountPrincipal actor, UUID orderId) {
        requirePharmacyOwns(actor, orderId);
        OrderStore.OrderRow row = orders.find(orderId).orElseThrow(StaffOrderService::missing);
        return customerOrders.read(orderId, row).withoutDeliveryOtp();
    }

    private OrderViews.Order decide(
            UUID orderId,
            JsonNode body,
            String expectedFrom,
            String approveTo,
            java.util.function.Consumer<UUID> guard) {
        OrderRules.Decision decision = OrderRules.decision(body);
        if (decision.problem() != null) {
            throw bad(decision.problem());
        }
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(StaffOrderService::missing);
        guard.accept(current.id());
        if (!expectedFrom.equals(current.status())) {
            throw conflict("Order cannot move from " + current.status());
        }
        String target = "approve".equals(decision.kind()) ? approveTo : OrderRules.CANCELLED;
        String note = "approve".equals(decision.kind()) ? null : decision.reason();
        if (orders.advance(orderId, expectedFrom, target, note, clock.instant()) != 1) {
            throw conflict("Order status has changed");
        }
        if (OrderRules.CANCELLED.equals(target)) {
            invoices.cancelForOrder(orderId);
            customerOrders.refundPrepaid(current);
        }
        notifyOrder(current, target, note);
        events.publishEvent(new OrderAssignmentChanged(orderId));
        return customerOrders.read(orderId, orders.find(orderId).orElseThrow());
    }

    private DocumentStore.Stored openFile(UUID orderId) {
        OrderStore.OrderRow row = orders.find(orderId).orElseThrow(StaffOrderService::missing);
        if (row.prescriptionUploadId() == null) {
            throw missing();
        }
        OrderStore.PrescriptionFile file =
                orders.prescriptionFile(row.prescriptionUploadId()).orElseThrow(StaffOrderService::missing);
        return documents.get(file.objectKey()).orElseThrow(StaffOrderService::missing);
    }

    private void requireRxOrder(UUID orderId) {
        boolean rx = false;
        for (OrderStore.LineRow line : orders.lines(orderId)) {
            if (line.requiresPrescription()) {
                rx = true;
                break;
            }
        }
        if (!rx) {
            throw missing();
        }
    }

    private void requirePharmacyOwns(AccountPrincipal actor, UUID orderId) {
        if (!orders.belongsToPharmacy(orderId, actor.pharmacyId())) {
            throw missing();
        }
    }

    private List<OrderViews.Order> views(List<OrderStore.OrderRow> rows) {
        return rows.stream().map(row -> customerOrders.read(row.id(), row)).toList();
    }

    private static List<String> adminStatuses(String filter) {
        if (filter == null || filter.isBlank() || "pending".equalsIgnoreCase(filter)) {
            return List.of(OrderRules.PRESCRIPTION_PENDING);
        }
        if ("forwarded".equalsIgnoreCase(filter)) {
            return List.of(
                    OrderRules.CONFIRMATION_PENDING,
                    OrderRules.ASSIGNING_RIDER,
                    OrderRules.RIDER_ASSIGNED,
                    OrderRules.RIDER_ARRIVED_PHARMACY,
                    OrderRules.RIDER_ON_THE_WAY,
                    OrderRules.RIDER_ARRIVED_CUSTOMER,
                    OrderRules.DELIVERED);
        }
        if ("rejected".equalsIgnoreCase(filter)) {
            return List.of(OrderRules.CANCELLED);
        }
        if ("all".equalsIgnoreCase(filter)) {
            return List.of(
                    OrderRules.PRESCRIPTION_PENDING,
                    OrderRules.CONFIRMATION_PENDING,
                    OrderRules.ASSIGNING_RIDER,
                    OrderRules.RIDER_ASSIGNED,
                    OrderRules.RIDER_ARRIVED_PHARMACY,
                    OrderRules.RIDER_ON_THE_WAY,
                    OrderRules.RIDER_ARRIVED_CUSTOMER,
                    OrderRules.DELIVERED,
                    OrderRules.CANCELLED);
        }
        throw bad("Status filter is not recognised");
    }

    private static void requireAdminReviewer(AccountPrincipal actor) {
        if (actor == null) {
            throw forbidden();
        }
        if (Access.platform(actor.accountType(), actor.disabled(), actor.subtypes(), "pharmacist")) {
            return;
        }
        if (actor.accountType() == AccountType.ADMIN && !actor.disabled()) {
            return;
        }
        throw forbidden();
    }

    private static void requireAdminViewer(AccountPrincipal actor) {
        if (actor == null) {
            throw forbidden();
        }
        if (actor.accountType() == AccountType.ADMIN && !actor.disabled()) {
            return;
        }
        if (Access.platform(actor.accountType(), actor.disabled(), actor.subtypes(), "pharmacist")) {
            return;
        }
        if (Access.platform(actor.accountType(), actor.disabled(), actor.subtypes(), "support")) {
            return;
        }
        throw forbidden();
    }

    private static AdminOrderViews.Summary summary(OrderStore.AdminSummaryRow row) {
        return new AdminOrderViews.Summary(
                row.id(),
                row.status(),
                row.statusNote(),
                row.createdAt(),
                row.updatedAt(),
                row.customerPhone(),
                row.customerName(),
                row.city(),
                row.pincode(),
                row.pharmacyNames(),
                row.lineCount(),
                row.requiresPrescription(),
                row.deliveryType(),
                row.paymentMethod(),
                row.paymentStatus(),
                row.couponCode(),
                row.riderAssigned(),
                money(row.merchandise()),
                money(row.discount()),
                money(row.payable()),
                row.currency());
    }

    private static OrderViews.Order withoutPaymentSession(OrderViews.Order order) {
        OrderViews.Payment payment = order.payment();
        if (payment == null || payment.sessionId() == null) {
            return order;
        }
        return new OrderViews.Order(
                order.id(),
                order.status(),
                order.statusNote(),
                order.riderAccountId(),
                order.paymentMethod(),
                order.deliveryType(),
                order.couponCode(),
                order.prescriptionUploadId(),
                order.prescriptionFileName(),
                order.prescriptionContentType(),
                order.lines(),
                order.pharmacies(),
                order.address(),
                order.deliveryInstructions(),
                order.eta(),
                order.reward(),
                order.customer(),
                order.currency(),
                order.merchandise(),
                order.delivery(),
                order.discount(),
                order.taxTotal(),
                order.platformFee(),
                order.handlingFee(),
                order.codFee(),
                order.instantFee(),
                order.payable(),
                order.createdAt(),
                order.updatedAt(),
                order.events(),
                new OrderViews.Payment(
                        payment.provider(), payment.status(), payment.environment(), payment.orderId(), null),
                order.checkoutOrderIds(),
                order.deliveryOtp(),
                order.handedTo(),
                order.handedToName(),
                order.rider());
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static void requirePharmacy(AccountPrincipal actor, String key) {
        if (!Access.pharmacy(
                actor.accountType(),
                actor.disabled(),
                actor.pharmacyRole(),
                actor.pharmacyId(),
                actor.pharmacyId(),
                actor.verificationStatus(),
                actor.permissions(),
                key)) {
            throw forbidden();
        }
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Order was not found");
    }

    private static ApiProblem missingPhoto() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Sealed parcel photo was not found");
    }

    private static ApiProblem forbidden() {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }

    private void notifyOrder(OrderStore.OrderRow current, String next, String note) {
        for (PushNotice notice :
                PushCopy.orderStatus(current.status(), next, current.accountId(), current.id(), note)) {
            events.publishEvent(notice);
        }
    }
}
