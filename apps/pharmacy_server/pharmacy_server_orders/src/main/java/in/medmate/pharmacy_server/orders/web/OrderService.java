package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.cart.web.CartService;
import in.medmate.pharmacy_server.cart.web.CartViews;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.customer.web.WalletService;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.store.PharmacyStore;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.cashfree.CashfreeNotices;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class OrderService {

    private final OrderStore orders;
    private final CartService carts;
    private final CartStore cartStore;
    private final AddressStore addresses;
    private final PharmacyStore pharmacies;
    private final WalletService wallets;
    private final CashfreePayments cashfree;
    private final Clock clock;

    public OrderService(
            OrderStore orders,
            CartService carts,
            CartStore cartStore,
            AddressStore addresses,
            PharmacyStore pharmacies,
            WalletService wallets,
            CashfreePayments cashfree,
            Clock clock) {
        this.orders = orders;
        this.carts = carts;
        this.cartStore = cartStore;
        this.addresses = addresses;
        this.pharmacies = pharmacies;
        this.wallets = wallets;
        this.cashfree = cashfree;
        this.clock = clock;
    }

    @Transactional
    public OrderViews.Order place(AccountPrincipal actor) {
        requireCustomer(actor);
        CartViews.Cart cart = carts.checkoutView(actor);
        if (!selectedMethodEnabled(cart)) {
            throw new ApiProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment method disabled", "PAYMENT_METHOD_DISABLED");
        }
        boolean online = online(cart.paymentMethod());
        UUID orderId = UUID.randomUUID();
        Instant now = clock.instant();
        UUID addressId =
                addresses.selected(actor.id()).map(AddressStore.AddressRow::id).orElse(null);
        CartViews.Totals totals = cart.totals();
        boolean requiresPrescription = false;
        for (CartViews.Line line : cart.lines()) {
            if (line.requiresPrescription()) {
                requiresPrescription = true;
                break;
            }
        }
        BigDecimal payable = amount(totals.payable());
        if (online && payable.compareTo(BigDecimal.ONE) < 0) {
            throw bad("Online payment needs at least 1.00");
        }
        OrderStore.OrderRow order = new OrderStore.OrderRow(
                orderId,
                actor.id(),
                addressId,
                cart.paymentMethod(),
                cart.deliveryType(),
                cart.coupon() == null ? null : cart.coupon().code(),
                cart.prescriptionUploadId(),
                online ? OrderRules.PAYMENT_PENDING : OrderRules.initialStatus(requiresPrescription),
                null,
                null,
                totals.currency(),
                amount(totals.merchandise()),
                amount(totals.delivery()),
                amount(totals.discount()),
                amount(totals.taxTotal()),
                amount(totals.platformFee()),
                amount(totals.handlingFee()),
                amount(totals.codFee()),
                amount(totals.instantFee()),
                payable,
                now,
                now,
                online ? "PENDING" : "NOT_REQUIRED",
                null,
                null);
        orders.insert(order);
        Map<UUID, OrderStore.PharmacyRow> grouped = new java.util.LinkedHashMap<>();
        for (CartViews.Line line : cart.lines()) {
            if (line.assignedPharmacyId() == null || !line.available()) {
                throw bad("Cart cannot be fulfilled");
            }
            orders.insertLine(new OrderStore.LineRow(
                    orderId,
                    line.productId(),
                    line.name(),
                    line.image(),
                    line.qty(),
                    line.assignedPharmacyId(),
                    amount(line.onlinePrice()),
                    amount(line.lineTotal()),
                    line.requiresPrescription()));
            grouped.computeIfAbsent(
                    line.assignedPharmacyId(),
                    key -> new OrderStore.PharmacyRow(
                            orderId,
                            key,
                            null,
                            null,
                            BigDecimal.ZERO,
                            BigDecimal.ZERO,
                            BigDecimal.ZERO,
                            BigDecimal.ZERO));
        }
        for (CartViews.StackPharmacy stackPharmacy : selectedStackPharmacies(cart)) {
            OrderStore.PharmacyRow row = grouped.get(stackPharmacy.pharmacyId());
            if (row != null) {
                grouped.put(
                        stackPharmacy.pharmacyId(),
                        new OrderStore.PharmacyRow(
                                orderId,
                                stackPharmacy.pharmacyId(),
                                stackPharmacy.name(),
                                stackPharmacy.distanceKm(),
                                amount(stackPharmacy.merchandise()),
                                stackPharmacy.deliveryCharge() == null
                                        ? BigDecimal.ZERO
                                        : amount(stackPharmacy.deliveryCharge().amount()),
                                amount(stackPharmacy.discount()),
                                amount(stackPharmacy.payable())));
            }
        }
        for (OrderStore.PharmacyRow row : grouped.values()) {
            orders.insertPharmacy(row);
        }
        if (online) {
            CashfreePayments.Session session = cashfree.openOrder(
                    orderId, payable, cart.paymentMethod(), actor.id(), actor.phone(), actor.displayName());
            orders.attachSession(orderId, session.orderId(), session.paymentSessionId(), now);
        } else {
            wallets.onOrderPlaced(actor.id(), orderId);
        }
        cartStore.clear(actor.id(), now);
        return read(orderId, orders.find(orderId).orElseThrow());
    }

    @Transactional
    public void acceptCashfree(String timestamp, String signature, byte[] body) {
        CashfreeNotices.accept(timestamp, signature, body, cashfree.secret(), new CashfreeNotices.Settlement() {
            @Override
            public void paid(String cashfreeOrderId, BigDecimal amount) {
                settlePaid(cashfreeOrderId, amount);
            }

            @Override
            public void failed(String cashfreeOrderId) {
                settleFailed(cashfreeOrderId);
            }
        });
    }

    /**
     * Confirms an online payment after the SDK callback or return URL. Checks Cashfree and settles
     * the same way as a signed webhook.
     */
    @Transactional
    public OrderViews.Order confirmPayment(AccountPrincipal actor, UUID orderId) {
        requireCustomer(actor);
        OrderStore.OrderRow order = owned(actor, orderId);
        if (!OrderRules.PAYMENT_PENDING.equals(order.status())) {
            return read(orderId, order);
        }
        if (order.cashfreeOrderId() == null) {
            throw bad("Order has no Cashfree payment");
        }
        CashfreePayments.GatewayOrder gateway = cashfree.readOrder(order.cashfreeOrderId());
        if (gateway.paid()) {
            settlePaid(gateway.orderId(), gateway.amount() == null ? order.payable() : gateway.amount());
        } else if (gateway.closed()) {
            settleFailed(gateway.orderId());
        }
        return read(orderId, orders.find(orderId).orElseThrow());
    }

    /** Opens a fresh Cashfree session for a payable order after a failed or dropped payment. */
    @Transactional
    public OrderViews.Order reopenPayment(AccountPrincipal actor, UUID orderId) {
        requireCustomer(actor);
        OrderStore.OrderRow order = owned(actor, orderId);
        if (!OrderRules.PAYMENT_PENDING.equals(order.status()) || !online(order.paymentMethod())) {
            throw conflict("Order is not payable online");
        }
        String cashfreeOrderId = orderId + "-r" + clock.instant().getEpochSecond();
        CashfreePayments.Session session = cashfree.openOrder(
                cashfreeOrderId,
                cashfreeOrderId,
                order.payable(),
                order.paymentMethod(),
                actor.id(),
                actor.phone(),
                actor.displayName());
        orders.attachSession(orderId, session.orderId(), session.paymentSessionId(), clock.instant());
        return read(orderId, orders.find(orderId).orElseThrow());
    }

    /** Confirms from the HTTPS return URL using the Cashfree order id in the query. */
    @Transactional
    public OrderViews.Order confirmByCashfreeOrderId(String cashfreeOrderId) {
        if (cashfreeOrderId == null || cashfreeOrderId.isBlank()) {
            throw bad("order_id is required");
        }
        OrderStore.OrderRow order =
                orders.findByCashfreeOrderId(cashfreeOrderId).orElseThrow(OrderService::missing);
        if (!OrderRules.PAYMENT_PENDING.equals(order.status())) {
            return read(order.id(), order);
        }
        CashfreePayments.GatewayOrder gateway = cashfree.readOrder(cashfreeOrderId);
        if (gateway.paid()) {
            settlePaid(gateway.orderId(), gateway.amount() == null ? order.payable() : gateway.amount());
        } else if (gateway.closed()) {
            settleFailed(gateway.orderId());
        }
        return read(order.id(), orders.find(order.id()).orElseThrow());
    }

    private void settlePaid(String cashfreeOrderId, BigDecimal amount) {
        OrderStore.OrderRow order =
                orders.findByCashfreeOrderId(cashfreeOrderId).orElse(null);
        if (order == null || !OrderRules.PAYMENT_PENDING.equals(order.status())) {
            return;
        }
        BigDecimal expected = order.payable().setScale(2, RoundingMode.HALF_UP);
        BigDecimal paid = amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP);
        if (paid == null || expected.compareTo(paid) != 0) {
            throw bad("Payment amount does not match the order");
        }
        boolean requiresPrescription = false;
        for (OrderStore.LineRow line : orders.lines(order.id())) {
            if (line.requiresPrescription()) {
                requiresPrescription = true;
                break;
            }
        }
        if (orders.markPaid(order.id(), OrderRules.initialStatus(requiresPrescription), clock.instant()) == 1) {
            wallets.onOrderPlaced(order.accountId(), order.id());
        }
    }

    private void settleFailed(String cashfreeOrderId) {
        OrderStore.OrderRow order =
                orders.findByCashfreeOrderId(cashfreeOrderId).orElse(null);
        if (order == null || !OrderRules.PAYMENT_PENDING.equals(order.status())) {
            return;
        }
        orders.markPaymentFailed(order.id(), clock.instant());
    }

    public OrderViews.OrderList mine(AccountPrincipal actor) {
        requireCustomer(actor);
        List<OrderViews.Order> views = new ArrayList<>();
        for (OrderStore.OrderRow row : orders.listForAccount(actor.id())) {
            views.add(read(row.id(), row));
        }
        return new OrderViews.OrderList(views, stats(views));
    }

    private static OrderViews.Stats stats(List<OrderViews.Order> views) {
        int active = 0;
        BigDecimal spent = BigDecimal.ZERO;
        for (OrderViews.Order order : views) {
            if (OrderRules.DELIVERED.equals(order.status())) {
                spent = spent.add(amount(order.payable()));
            } else if (!OrderRules.CANCELLED.equals(order.status())) {
                active += 1;
            }
        }
        return new OrderViews.Stats(views.size(), active, money(spent));
    }

    public OrderViews.Order readMine(AccountPrincipal actor, UUID orderId) {
        requireCustomer(actor);
        return read(orderId, owned(actor, orderId));
    }

    @Transactional
    public OrderViews.Order cancel(AccountPrincipal actor, UUID orderId) {
        requireCustomer(actor);
        OrderStore.OrderRow current = owned(actor, orderId);
        if (!OrderRules.cancellable(current.status())) {
            throw conflict("Order cannot be cancelled now");
        }
        if (orders.advance(orderId, current.status(), OrderRules.CANCELLED, clock.instant()) != 1) {
            throw conflict("Order status has changed");
        }
        return read(orderId, orders.find(orderId).orElseThrow());
    }

    OrderViews.Order read(UUID orderId, OrderStore.OrderRow order) {
        List<OrderViews.Line> lines = new ArrayList<>();
        for (OrderStore.LineRow line : orders.lines(orderId)) {
            lines.add(new OrderViews.Line(
                    line.pharmacyId(),
                    line.productId(),
                    line.name(),
                    line.image(),
                    line.qty(),
                    money(line.unitPrice()),
                    money(line.lineTotal()),
                    line.requiresPrescription()));
        }
        List<OrderViews.Pharmacy> pharmacyViews = new ArrayList<>();
        Double maxDistance = null;
        for (OrderStore.PharmacyRow row : orders.pharmacies(orderId)) {
            PharmacyStore.InvoiceRow invoice =
                    pharmacies.invoiceSettings(row.pharmacyId()).orElse(null);
            String name =
                    row.name() != null && !row.name().isBlank() ? row.name() : invoice == null ? null : invoice.name();
            String licence = invoice == null ? null : blankToNull(invoice.drugLicenceNo());
            String pharmacist = invoice == null ? null : blankToNull(invoice.pharmacistName());
            if (row.distanceKm() != null) {
                maxDistance = maxDistance == null ? row.distanceKm() : Math.max(maxDistance, row.distanceKm());
            }
            pharmacyViews.add(new OrderViews.Pharmacy(
                    row.pharmacyId(),
                    name,
                    row.distanceKm(),
                    licence,
                    pharmacist,
                    money(row.merchandise()),
                    money(row.delivery()),
                    money(row.discount()),
                    money(row.payable())));
        }
        List<OrderViews.Event> events = new ArrayList<>();
        for (OrderStore.EventRow row : orders.events(orderId)) {
            events.add(new OrderViews.Event(row.status(), row.occurredAt()));
        }
        AddressStore.AddressRow addressRow = order.addressId() == null
                ? null
                : addresses.find(order.accountId(), order.addressId()).orElse(null);
        OrderViews.Address address = addressRow == null ? null : addressView(addressRow);
        String instructions = addressRow == null ? null : instructions(addressRow);
        OrderViews.Eta eta = eta(maxDistance);
        WalletService.OrderReward reward = wallets.rewardForOrder(order.accountId(), orderId);
        OrderStore.CustomerRef customerRef = orders.customer(order.accountId()).orElse(null);
        OrderViews.Customer customer = customerRef == null
                ? null
                : new OrderViews.Customer(customerRef.accountId(), customerRef.phone(), customerRef.displayName());
        OrderStore.PrescriptionFile prescription = order.prescriptionUploadId() == null
                ? null
                : orders.prescriptionFile(order.prescriptionUploadId()).orElse(null);
        return new OrderViews.Order(
                order.id(),
                order.status(),
                order.statusNote(),
                order.riderAccountId(),
                order.paymentMethod(),
                order.deliveryType(),
                order.couponCode(),
                order.prescriptionUploadId(),
                prescription == null ? null : prescription.fileName(),
                prescription == null ? null : prescription.contentType(),
                lines,
                pharmacyViews,
                address,
                instructions,
                eta,
                new OrderViews.Reward(reward.earned(), reward.walletBalance()),
                customer,
                order.currency(),
                money(order.merchandise()),
                money(order.delivery()),
                money(order.discount()),
                money(order.taxTotal()),
                money(order.platformFee()),
                money(order.handlingFee()),
                money(order.codFee()),
                money(order.instantFee()),
                money(order.payable()),
                order.createdAt(),
                order.updatedAt(),
                events,
                payment(order));
    }

    private OrderViews.Payment payment(OrderStore.OrderRow order) {
        if (order.cashfreeOrderId() == null) {
            return null;
        }
        boolean pending = OrderRules.PAYMENT_PENDING.equals(order.status());
        return new OrderViews.Payment(
                "cashfree",
                order.paymentStatus(),
                cashfree.environment(),
                order.cashfreeOrderId(),
                pending ? order.paymentSessionId() : null);
    }

    private static boolean online(String paymentMethod) {
        return "CARD".equals(paymentMethod) || "UPI".equals(paymentMethod);
    }

    private static boolean selectedMethodEnabled(CartViews.Cart cart) {
        if (cart.paymentMethod() == null) {
            return false;
        }
        for (CartViews.PaymentMethod method : cart.paymentMethods()) {
            if (cart.paymentMethod().equals(method.type())) {
                return method.enabled();
            }
        }
        return false;
    }

    private static List<CartViews.StackPharmacy> selectedStackPharmacies(CartViews.Cart cart) {
        for (CartViews.Stack stack : cart.stacks()) {
            if (stack.selected()) {
                return stack.pharmacies();
            }
        }
        return List.of();
    }

    private OrderStore.OrderRow owned(AccountPrincipal actor, UUID orderId) {
        OrderStore.OrderRow order = orders.find(orderId).orElseThrow(OrderService::missing);
        if (!order.accountId().equals(actor.id())) {
            throw missing();
        }
        return order;
    }

    private static OrderViews.Address addressView(AddressStore.AddressRow row) {
        return new OrderViews.Address(
                row.label(),
                row.line1(),
                row.line2(),
                row.landmark(),
                row.city(),
                row.pincode(),
                row.receiverName(),
                row.receiverPhone());
    }

    private static String instructions(AddressStore.AddressRow row) {
        List<String> parts = new ArrayList<>();
        if (row.callOnArrival()) {
            parts.add("Call on arrival");
        }
        if (row.leaveWithSecurity()) {
            parts.add("Leave with security");
        }
        if (row.dontRingBell()) {
            parts.add("Don't ring the bell");
        }
        if (row.liftNotWorking()) {
            parts.add("Lift not working");
        }
        if (row.riderNote() != null && !row.riderNote().isBlank()) {
            parts.add(row.riderNote().trim());
        }
        if (parts.isEmpty()) {
            return null;
        }
        return String.join(" · ", parts);
    }

    private static OrderViews.Eta eta(Double distanceKm) {
        if (distanceKm == null) {
            return new OrderViews.Eta(null, null, null);
        }
        int low = OrderRules.deliveryMinutes(distanceKm);
        return new OrderViews.Eta(distanceKm, low, OrderRules.deliveryMinutesHigh(low));
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    private static BigDecimal amount(String value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value);
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static void requireCustomer(AccountPrincipal actor) {
        if (!CustomerAccess.allowed(actor)) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
        }
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Order was not found");
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }
}
