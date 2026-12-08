package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.billing.web.OnlineInvoiceService;
import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.cart.web.CartService;
import in.medmate.pharmacy_server.cart.web.CartViews;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.customer.web.WalletService;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.store.PharmacyStore;
import in.medmate.pharmacy_server.orders.CodCollection;
import in.medmate.pharmacy_server.orders.DeliveryOtp;
import in.medmate.pharmacy_server.orders.OrderAssignmentChanged;
import in.medmate.pharmacy_server.orders.OrderRefundRules;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.OrderSplitRules;
import in.medmate.pharmacy_server.orders.cashfree.CashfreeNotices;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushCopy;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
public class OrderService {

    private final OrderStore orders;
    private final CartService carts;
    private final CartStore cartStore;
    private final AddressStore addresses;
    private final PharmacyStore pharmacies;
    private final WalletService wallets;
    private final CashfreePayments cashfree;
    private final OnlineInvoiceService invoices;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public OrderService(
            OrderStore orders,
            CartService carts,
            CartStore cartStore,
            AddressStore addresses,
            PharmacyStore pharmacies,
            WalletService wallets,
            CashfreePayments cashfree,
            OnlineInvoiceService invoices,
            Clock clock,
            ApplicationEventPublisher events) {
        this.orders = orders;
        this.carts = carts;
        this.cartStore = cartStore;
        this.addresses = addresses;
        this.pharmacies = pharmacies;
        this.wallets = wallets;
        this.cashfree = cashfree;
        this.invoices = invoices;
        this.clock = clock;
        this.events = events;
    }

    @Transactional
    public OrderViews.Order place(AccountPrincipal actor) {
        requireCustomer(actor);
        CartViews.Cart cart = carts.checkoutView(actor);
        if (!selectedMethodEnabled(cart)) {
            throw new ApiProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment method disabled", "PAYMENT_METHOD_DISABLED");
        }
        boolean online = online(cart.paymentMethod());
        List<Slice> slices = slices(cart);
        Instant now = clock.instant();
        UUID addressId =
                addresses.selected(actor.id()).map(AddressStore.AddressRow::id).orElse(null);
        BigDecimal payable = amount(cart.totals().payable());
        if (online && payable.compareTo(BigDecimal.ONE) < 0) {
            throw bad("Online payment needs at least 1.00");
        }
        if (!online) {
            UUID checkoutId = UUID.randomUUID();
            UUID first = null;
            for (Slice slice : slices) {
                UUID orderId = UUID.randomUUID();
                String status = OrderRules.initialStatus(slice.requiresPrescription());
                insertSlice(
                        orderId,
                        checkoutId,
                        actor.id(),
                        addressId,
                        cart.paymentMethod(),
                        cart.deliveryType(),
                        cart.coupon() == null ? null : cart.coupon().code(),
                        slice.requiresPrescription() ? cart.prescriptionUploadId() : null,
                        status,
                        cart.totals().currency(),
                        slice,
                        now,
                        "NOT_REQUIRED");
                notifyOrder(null, status, actor.id(), orderId, null);
                if (first == null) {
                    first = orderId;
                    wallets.onOrderPlaced(actor.id(), orderId);
                }
            }
            cartStore.clear(actor.id(), now);
            return read(first, orders.find(first).orElseThrow());
        }
        UUID orderId = UUID.randomUUID();
        CartViews.Totals totals = cart.totals();
        orders.insert(new OrderStore.OrderRow(
                orderId,
                actor.id(),
                addressId,
                cart.paymentMethod(),
                cart.deliveryType(),
                cart.coupon() == null ? null : cart.coupon().code(),
                cart.prescriptionUploadId(),
                OrderRules.PAYMENT_PENDING,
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
                "PENDING",
                null,
                null,
                orderId,
                DeliveryOtp.issue(),
                null));
        for (Slice slice : slices) {
            writeSlice(orderId, slice);
        }
        CashfreePayments.Session session = cashfree.openOrder(
                orderId, payable, cart.paymentMethod(), actor.id(), actor.phone(), actor.displayName());
        orders.attachSession(orderId, session.orderId(), session.paymentSessionId(), now);
        cartStore.clear(actor.id(), now);
        return read(orderId, orders.find(orderId).orElseThrow());
    }

    @Transactional
    public void acceptCashfree(String timestamp, String signature, byte[] body) {
        CashfreeNotices.accept(timestamp, signature, body, cashfree.secret(), new CashfreeNotices.Settlement() {
            @Override
            public void paid(String cashfreeOrderId, BigDecimal amount) {
                if (!settleCollection(cashfreeOrderId, amount)) {
                    settlePaid(cashfreeOrderId, amount);
                }
            }

            @Override
            public void failed(String cashfreeOrderId) {
                if (!collection(cashfreeOrderId)) {
                    settleFailed(cashfreeOrderId);
                }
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

    /**
     * Marks a doorstep COD collection paid and tells the assigned rider. The order status does not
     * change. Returns true when this Cashfree id belongs to a collection, including one already paid.
     */
    public boolean settleCollection(String cashfreeOrderId, BigDecimal amount) {
        OrderStore.OrderRow order =
                orders.findByCashfreeOrderId(cashfreeOrderId).orElse(null);
        if (order == null || !CodCollection.collection(order.paymentMethod(), order.status())) {
            return false;
        }
        if (OrderRules.CANCELLED.equals(order.status()) || OrderRules.DELIVERED.equals(order.status())) {
            return true;
        }
        BigDecimal expected = order.payable().setScale(2, RoundingMode.HALF_UP);
        BigDecimal paid = amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP);
        if (paid == null || expected.compareTo(paid) != 0) {
            throw bad("Payment amount does not match the order");
        }
        if (orders.markCollectionPaid(order.id(), clock.instant()) == 1 && order.riderAccountId() != null) {
            events.publishEvent(PushCopy.paymentCollected(order.riderAccountId(), order.id(), expected));
        }
        return true;
    }

    private boolean collection(String cashfreeOrderId) {
        OrderStore.OrderRow order =
                orders.findByCashfreeOrderId(cashfreeOrderId).orElse(null);
        return order != null && CodCollection.collection(order.paymentMethod(), order.status());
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
        Instant now = clock.instant();
        List<OrderStore.PharmacyRow> pharmacyRows = orders.pharmacies(order.id());
        List<OrderStore.LineRow> lineRows = orders.lines(order.id());
        if (pharmacyRows.size() <= 1) {
            boolean requiresPrescription = false;
            for (OrderStore.LineRow line : lineRows) {
                if (line.requiresPrescription()) {
                    requiresPrescription = true;
                    break;
                }
            }
            String next = OrderRules.initialStatus(requiresPrescription);
            if (orders.markPaid(order.id(), next, now) == 1) {
                wallets.onOrderPlaced(order.accountId(), order.id());
                notifyOrder(OrderRules.PAYMENT_PENDING, next, order.accountId(), order.id(), null);
            }
            return;
        }
        List<StoredSlice> stored = storedSlices(order, pharmacyRows, lineRows);
        StoredSlice first = stored.get(0);
        String firstStatus = OrderRules.initialStatus(first.requiresPrescription());
        if (orders.markPaid(order.id(), firstStatus, now) != 1) {
            return;
        }
        notifyOrder(OrderRules.PAYMENT_PENDING, firstStatus, order.accountId(), order.id(), null);
        rewrite(order.id(), first, first.requiresPrescription() ? order.prescriptionUploadId() : null, now);
        UUID checkoutId = order.checkoutId() == null ? order.id() : order.checkoutId();
        for (int index = 1; index < stored.size(); index++) {
            StoredSlice slice = stored.get(index);
            UUID extraId = UUID.randomUUID();
            String status = OrderRules.initialStatus(slice.requiresPrescription());
            insertStored(
                    extraId,
                    checkoutId,
                    order,
                    slice,
                    slice.requiresPrescription() ? order.prescriptionUploadId() : null,
                    now);
            notifyOrder(null, status, order.accountId(), extraId, null);
        }
        wallets.onOrderPlaced(order.accountId(), order.id());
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
        invoices.cancelForOrder(orderId);
        refundPrepaid(current);
        notifyOrder(current.status(), OrderRules.CANCELLED, actor.id(), orderId, null);
        events.publishEvent(new OrderAssignmentChanged(orderId));
        return read(orderId, orders.find(orderId).orElseThrow());
    }

    /**
     * Refunds a captured card or UPI payment and keeps the platform fee. Cash on delivery is not
     * refunded. An order still waiting for payment is refunded only when Cashfree has already
     * captured it.
     */
    public void refundPrepaid(OrderStore.OrderRow order) {
        if (!online(order.paymentMethod())) {
            return;
        }
        BigDecimal captured = captured(order);
        if (captured == null) {
            return;
        }
        BigDecimal amount = OrderRefundRules.amount(captured, order.platformFee());
        if (amount == null) {
            return;
        }
        String cashfreeOrderId = cashfreeOrderId(order);
        if (cashfreeOrderId == null) {
            throw new ApiProblem(HttpStatus.BAD_GATEWAY, "Refund failed", "Order has no Cashfree payment");
        }
        cashfree.refund(cashfreeOrderId, OrderRefundRules.refundId(order.id()), amount);
        orders.markRefunded(order.id(), clock.instant());
    }

    private BigDecimal captured(OrderStore.OrderRow order) {
        if ("PAID".equals(order.paymentStatus())) {
            return order.payable();
        }
        if (!"PENDING".equals(order.paymentStatus()) || order.cashfreeOrderId() == null) {
            return null;
        }
        CashfreePayments.GatewayOrder gateway = cashfree.readOrder(order.cashfreeOrderId());
        if (!gateway.paid()) {
            return null;
        }
        if (gateway.amount() == null || order.payable() == null) {
            return gateway.amount() == null ? order.payable() : gateway.amount();
        }
        return gateway.amount().min(order.payable());
    }

    private String cashfreeOrderId(OrderStore.OrderRow order) {
        if (order.cashfreeOrderId() != null && !order.cashfreeOrderId().isBlank()) {
            return order.cashfreeOrderId();
        }
        if (order.checkoutId() == null) {
            return null;
        }
        return orders.cashfreeOrderIdForCheckout(order.checkoutId()).orElse(null);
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
            OrderStore.PharmacyPlace place =
                    orders.pharmacyPlace(row.pharmacyId()).orElse(null);
            pharmacyViews.add(new OrderViews.Pharmacy(
                    row.pharmacyId(),
                    name,
                    row.distanceKm(),
                    licence,
                    pharmacist,
                    money(row.merchandise()),
                    money(row.delivery()),
                    money(row.discount()),
                    money(row.payable()),
                    place == null ? null : blankToNull(place.phone()),
                    place == null ? null : blankToNull(place.address()),
                    place == null ? null : blankToNull(place.city()),
                    place == null ? null : place.latitude(),
                    place == null ? null : place.longitude()));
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
        OrderStore.Handover handover = orders.handover(order.id()).orElse(null);
        OrderViews.Rider rider = riderView(order.riderAccountId());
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
                payment(order),
                checkoutOrderIds(order),
                order.deliveryOtp(),
                handover == null ? null : handover.receiver(),
                handover == null ? null : handover.name(),
                rider);
    }

    private OrderViews.Rider riderView(UUID riderAccountId) {
        if (riderAccountId == null) {
            return null;
        }
        OrderStore.CustomerRef ref = orders.customer(riderAccountId).orElse(null);
        if (ref == null) {
            return null;
        }
        String phone = blankToNull(ref.phone());
        String name = blankToNull(ref.displayName());
        if (phone == null && name == null) {
            return null;
        }
        return new OrderViews.Rider(phone, name);
    }

    private List<UUID> checkoutOrderIds(OrderStore.OrderRow order) {
        if (order.checkoutId() == null) {
            return List.of();
        }
        List<UUID> ids = orders.checkoutOrderIds(order.checkoutId());
        if (ids.size() <= 1) {
            return List.of();
        }
        return ids;
    }

    private void insertSlice(
            UUID orderId,
            UUID checkoutId,
            UUID accountId,
            UUID addressId,
            String paymentMethod,
            String deliveryType,
            String couponCode,
            UUID prescriptionUploadId,
            String status,
            String currency,
            Slice slice,
            Instant now,
            String paymentStatus) {
        OrderSplitRules.Share share = slice.share();
        orders.insert(new OrderStore.OrderRow(
                orderId,
                accountId,
                addressId,
                paymentMethod,
                deliveryType,
                couponCode,
                prescriptionUploadId,
                status,
                null,
                null,
                currency,
                share.merchandise(),
                share.delivery(),
                share.discount(),
                share.taxTotal(),
                share.platformFee(),
                share.handlingFee(),
                share.codFee(),
                share.instantFee(),
                share.payable(),
                now,
                now,
                paymentStatus,
                null,
                null,
                checkoutId,
                DeliveryOtp.issue(),
                null));
        writeSlice(orderId, slice);
    }

    private void insertStored(
            UUID orderId,
            UUID checkoutId,
            OrderStore.OrderRow source,
            StoredSlice slice,
            UUID prescriptionUploadId,
            Instant now) {
        OrderSplitRules.Share share = slice.share();
        orders.insert(new OrderStore.OrderRow(
                orderId,
                source.accountId(),
                source.addressId(),
                source.paymentMethod(),
                source.deliveryType(),
                source.couponCode(),
                prescriptionUploadId,
                OrderRules.initialStatus(slice.requiresPrescription()),
                null,
                null,
                source.currency(),
                share.merchandise(),
                share.delivery(),
                share.discount(),
                share.taxTotal(),
                share.platformFee(),
                share.handlingFee(),
                share.codFee(),
                share.instantFee(),
                share.payable(),
                now,
                now,
                "PAID",
                null,
                null,
                checkoutId,
                DeliveryOtp.issue(),
                null));
        for (OrderStore.LineRow line : slice.lines()) {
            orders.insertLine(new OrderStore.LineRow(
                    orderId,
                    line.productId(),
                    line.name(),
                    line.image(),
                    line.qty(),
                    line.pharmacyId(),
                    line.unitPrice(),
                    line.lineTotal(),
                    line.requiresPrescription()));
        }
        orders.insertPharmacy(pharmacyRow(orderId, slice));
    }

    private void rewrite(UUID orderId, StoredSlice slice, UUID prescriptionUploadId, Instant now) {
        OrderSplitRules.Share share = slice.share();
        orders.applyShare(
                orderId,
                share.merchandise(),
                share.delivery(),
                share.discount(),
                share.taxTotal(),
                share.platformFee(),
                share.handlingFee(),
                share.codFee(),
                share.instantFee(),
                share.payable(),
                prescriptionUploadId,
                now);
        orders.deleteLines(orderId);
        orders.deletePharmacies(orderId);
        for (OrderStore.LineRow line : slice.lines()) {
            orders.insertLine(line);
        }
        orders.insertPharmacy(pharmacyRow(orderId, slice));
    }

    private void writeSlice(UUID orderId, Slice slice) {
        for (CartViews.Line line : slice.lines()) {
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
        }
        OrderSplitRules.Share share = slice.share();
        orders.insertPharmacy(new OrderStore.PharmacyRow(
                orderId,
                share.pharmacyId(),
                slice.name(),
                slice.distanceKm(),
                share.merchandise(),
                share.delivery(),
                share.discount(),
                OrderSplitRules.goodsPayable(share)));
    }

    private static OrderStore.PharmacyRow pharmacyRow(UUID orderId, StoredSlice slice) {
        OrderSplitRules.Share share = slice.share();
        return new OrderStore.PharmacyRow(
                orderId,
                share.pharmacyId(),
                slice.name(),
                slice.distanceKm(),
                share.merchandise(),
                share.delivery(),
                share.discount(),
                OrderSplitRules.goodsPayable(share));
    }

    private List<Slice> slices(CartViews.Cart cart) {
        Map<UUID, List<CartViews.Line>> byPharmacy = new LinkedHashMap<>();
        for (CartViews.Line line : cart.lines()) {
            if (line.assignedPharmacyId() == null || !line.available()) {
                throw bad("Cart cannot be fulfilled");
            }
            byPharmacy
                    .computeIfAbsent(line.assignedPharmacyId(), key -> new ArrayList<>())
                    .add(line);
        }
        Map<UUID, CartViews.StackPharmacy> selected = new LinkedHashMap<>();
        for (CartViews.StackPharmacy pharmacy : selectedStackPharmacies(cart)) {
            selected.put(pharmacy.pharmacyId(), pharmacy);
        }
        List<UUID> pharmacyIds = new ArrayList<>(byPharmacy.keySet());
        pharmacyIds.sort(Comparator.comparing(UUID::toString));
        List<OrderSplitRules.Part> parts = new ArrayList<>();
        for (UUID pharmacyId : pharmacyIds) {
            CartViews.StackPharmacy stack = selected.get(pharmacyId);
            if (stack == null) {
                throw bad("Cart cannot be fulfilled");
            }
            parts.add(new OrderSplitRules.Part(
                    pharmacyId,
                    amount(stack.merchandise()),
                    stack.deliveryCharge() == null
                            ? BigDecimal.ZERO
                            : amount(stack.deliveryCharge().amount()),
                    amount(stack.discount())));
        }
        CartViews.Totals totals = cart.totals();
        List<OrderSplitRules.Share> shares = OrderSplitRules.shares(
                parts,
                new OrderSplitRules.Fees(
                        amount(totals.taxTotal()),
                        amount(totals.platformFee()),
                        amount(totals.handlingFee()),
                        amount(totals.codFee()),
                        amount(totals.instantFee())));
        List<Slice> slices = new ArrayList<>();
        for (OrderSplitRules.Share share : shares) {
            CartViews.StackPharmacy stack = selected.get(share.pharmacyId());
            List<CartViews.Line> lines = byPharmacy.get(share.pharmacyId());
            boolean requiresPrescription = false;
            for (CartViews.Line line : lines) {
                if (line.requiresPrescription()) {
                    requiresPrescription = true;
                    break;
                }
            }
            slices.add(new Slice(share, stack.name(), stack.distanceKm(), requiresPrescription, lines));
        }
        return slices;
    }

    private static List<StoredSlice> storedSlices(
            OrderStore.OrderRow order, List<OrderStore.PharmacyRow> pharmacies, List<OrderStore.LineRow> lines) {
        List<OrderStore.PharmacyRow> sorted = new ArrayList<>(pharmacies);
        sorted.sort(Comparator.comparing(row -> row.pharmacyId().toString()));
        List<OrderSplitRules.Part> parts = new ArrayList<>();
        for (OrderStore.PharmacyRow row : sorted) {
            parts.add(new OrderSplitRules.Part(row.pharmacyId(), row.merchandise(), row.delivery(), row.discount()));
        }
        List<OrderSplitRules.Share> shares = OrderSplitRules.shares(
                parts,
                new OrderSplitRules.Fees(
                        order.taxTotal(),
                        order.platformFee(),
                        order.handlingFee(),
                        order.codFee(),
                        order.instantFee()));
        Map<UUID, List<OrderStore.LineRow>> byPharmacy = new LinkedHashMap<>();
        for (OrderStore.LineRow line : lines) {
            byPharmacy
                    .computeIfAbsent(line.pharmacyId(), key -> new ArrayList<>())
                    .add(line);
        }
        List<StoredSlice> stored = new ArrayList<>();
        for (int index = 0; index < sorted.size(); index++) {
            OrderStore.PharmacyRow row = sorted.get(index);
            List<OrderStore.LineRow> pharmacyLines = byPharmacy.getOrDefault(row.pharmacyId(), List.of());
            boolean requiresPrescription = false;
            for (OrderStore.LineRow line : pharmacyLines) {
                if (line.requiresPrescription()) {
                    requiresPrescription = true;
                    break;
                }
            }
            stored.add(new StoredSlice(
                    shares.get(index), row.name(), row.distanceKm(), requiresPrescription, pharmacyLines));
        }
        return stored;
    }

    private record Slice(
            OrderSplitRules.Share share,
            String name,
            Double distanceKm,
            boolean requiresPrescription,
            List<CartViews.Line> lines) {}

    private record StoredSlice(
            OrderSplitRules.Share share,
            String name,
            Double distanceKm,
            boolean requiresPrescription,
            List<OrderStore.LineRow> lines) {}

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
                row.latitude(),
                row.longitude(),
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

    private void notifyOrder(String previous, String next, UUID accountId, UUID orderId, String note) {
        for (PushNotice notice : PushCopy.orderStatus(previous, next, accountId, orderId, note)) {
            events.publishEvent(notice);
        }
    }
}
