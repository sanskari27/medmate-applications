package in.medmate.pharmacy_server.orders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.cart.web.CartService;
import in.medmate.pharmacy_server.cart.web.CartViews;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.orders.OrderRules;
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
    private final Clock clock;

    public OrderService(
            OrderStore orders, CartService carts, CartStore cartStore, AddressStore addresses, Clock clock) {
        this.orders = orders;
        this.carts = carts;
        this.cartStore = cartStore;
        this.addresses = addresses;
        this.clock = clock;
    }

    @Transactional
    public OrderViews.Order place(AccountPrincipal actor) {
        requireCustomer(actor);
        CartViews.Cart cart = carts.checkoutView(actor);
        UUID orderId = UUID.randomUUID();
        Instant now = clock.instant();
        UUID addressId =
                addresses.selected(actor.id()).map(AddressStore.AddressRow::id).orElse(null);
        CartViews.Totals totals = cart.totals();
        OrderStore.OrderRow order = new OrderStore.OrderRow(
                orderId,
                actor.id(),
                addressId,
                cart.paymentMethod(),
                cart.deliveryType(),
                cart.coupon() == null ? null : cart.coupon().code(),
                cart.prescriptionUploadId(),
                OrderRules.CONFIRMATION_PENDING,
                totals.currency(),
                amount(totals.merchandise()),
                amount(totals.delivery()),
                amount(totals.discount()),
                amount(totals.taxTotal()),
                amount(totals.platformFee()),
                amount(totals.handlingFee()),
                amount(totals.codFee()),
                amount(totals.instantFee()),
                amount(totals.payable()),
                now,
                now);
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
                    line.qty(),
                    line.assignedPharmacyId(),
                    amount(line.onlinePrice()),
                    amount(line.lineTotal()),
                    line.requiresPrescription()));
            grouped.computeIfAbsent(
                    line.assignedPharmacyId(),
                    key -> new OrderStore.PharmacyRow(
                            orderId, key, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        }
        for (CartViews.StackPharmacy stackPharmacy : selectedStackPharmacies(cart)) {
            OrderStore.PharmacyRow row = grouped.get(stackPharmacy.pharmacyId());
            if (row != null) {
                grouped.put(
                        stackPharmacy.pharmacyId(),
                        new OrderStore.PharmacyRow(
                                orderId,
                                stackPharmacy.pharmacyId(),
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
        cartStore.clear(actor.id(), now);
        return read(orderId, order);
    }

    public OrderViews.OrderList mine(AccountPrincipal actor) {
        requireCustomer(actor);
        List<OrderViews.Order> views = new ArrayList<>();
        for (OrderStore.OrderRow row : orders.listForAccount(actor.id())) {
            views.add(read(row.id(), row));
        }
        return new OrderViews.OrderList(views);
    }

    public OrderViews.Order readMine(AccountPrincipal actor, UUID orderId) {
        requireCustomer(actor);
        return read(orderId, owned(actor, orderId));
    }

    @Transactional
    public OrderViews.Order advance(AccountPrincipal actor, UUID orderId, JsonNode body) {
        requireCustomer(actor);
        OrderRules.StatusChange change = statusChange(body);
        if (change.problem() != null) {
            throw bad(change.problem());
        }
        OrderStore.OrderRow current = owned(actor, orderId);
        String target = change.status();
        if (!OrderRules.canReach(current.status(), target)) {
            throw conflict("Order cannot move from " + current.status() + " to " + target);
        }
        if (orders.advance(orderId, current.status(), target, clock.instant()) != 1) {
            throw conflict("Order status has changed");
        }
        return read(orderId, orders.find(orderId).orElseThrow());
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

    private static OrderRules.StatusChange statusChange(JsonNode body) {
        if (body == null
                || !body.isObject()
                || body.get("action") == null
                || !body.get("action").isTextual()) {
            return new OrderRules.StatusChange(null, "Action is required");
        }
        return OrderRules.advance(body.get("action").asText().trim().toLowerCase());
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

    private OrderViews.Order read(UUID orderId, OrderStore.OrderRow order) {
        List<OrderViews.Line> lines = new ArrayList<>();
        for (OrderStore.LineRow line : orders.lines(orderId)) {
            lines.add(new OrderViews.Line(
                    line.pharmacyId(),
                    line.productId(),
                    line.name(),
                    line.qty(),
                    money(line.unitPrice()),
                    money(line.lineTotal()),
                    line.requiresPrescription()));
        }
        List<OrderViews.Pharmacy> pharmacies = new ArrayList<>();
        for (OrderStore.PharmacyRow row : orders.pharmacies(orderId)) {
            pharmacies.add(new OrderViews.Pharmacy(
                    row.pharmacyId(),
                    money(row.merchandise()),
                    money(row.delivery()),
                    money(row.discount()),
                    money(row.payable())));
        }
        List<OrderViews.Event> events = new ArrayList<>();
        for (OrderStore.EventRow row : orders.events(orderId)) {
            events.add(new OrderViews.Event(row.status(), row.occurredAt()));
        }
        return new OrderViews.Order(
                order.id(),
                order.status(),
                order.paymentMethod(),
                order.deliveryType(),
                order.couponCode(),
                order.prescriptionUploadId(),
                lines,
                pharmacies,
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
                events);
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
