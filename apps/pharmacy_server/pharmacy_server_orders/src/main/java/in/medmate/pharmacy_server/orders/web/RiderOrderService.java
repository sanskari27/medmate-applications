package in.medmate.pharmacy_server.orders.web;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushCopy;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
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
public class RiderOrderService {

    private final OrderStore orders;
    private final OrderService customerOrders;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public RiderOrderService(
            OrderStore orders, OrderService customerOrders, Clock clock, ApplicationEventPublisher events) {
        this.orders = orders;
        this.customerOrders = customerOrders;
        this.clock = clock;
        this.events = events;
    }

    public OrderViews.OrderList list(AccountPrincipal actor) {
        requireRider(actor);
        List<OrderViews.Order> views = new ArrayList<>();
        for (OrderStore.OrderRow row : orders.listAssignable()) {
            views.add(customerOrders.read(row.id(), row));
        }
        for (OrderStore.OrderRow row : orders.listForRider(actor.id())) {
            views.add(customerOrders.read(row.id(), row));
        }
        return OrderViews.OrderList.of(views);
    }

    public OrderViews.Order read(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        OrderStore.OrderRow row = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (OrderRules.ASSIGNING_RIDER.equals(row.status()) && row.riderAccountId() == null) {
            return customerOrders.read(orderId, row);
        }
        if (actor.id().equals(row.riderAccountId())) {
            return customerOrders.read(orderId, row);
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
        if (orders.claim(orderId, actor.id(), clock.instant()) != 1) {
            throw conflict("Order was already claimed");
        }
        notifyOrder(current, OrderRules.RIDER_ASSIGNED);
        return customerOrders.read(orderId, orders.find(orderId).orElseThrow());
    }

    @Transactional
    public OrderViews.Order onTheWay(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        return advance(actor, orderId, OrderRules.RIDER_ASSIGNED, OrderRules.RIDER_ON_THE_WAY);
    }

    @Transactional
    public OrderViews.Order deliver(AccountPrincipal actor, UUID orderId) {
        requireRider(actor);
        return advance(actor, orderId, OrderRules.RIDER_ON_THE_WAY, OrderRules.DELIVERED);
    }

    private OrderViews.Order advance(AccountPrincipal actor, UUID orderId, String from, String to) {
        OrderStore.OrderRow current = orders.find(orderId).orElseThrow(RiderOrderService::missing);
        if (!from.equals(current.status()) || !actor.id().equals(current.riderAccountId())) {
            throw conflict("Order cannot move from " + current.status());
        }
        if (orders.advanceForRider(orderId, actor.id(), from, to, clock.instant()) != 1) {
            throw conflict("Order status has changed");
        }
        notifyOrder(current, to);
        return customerOrders.read(orderId, orders.find(orderId).orElseThrow());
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
