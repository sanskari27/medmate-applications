package in.medmate.pharmacy_server.orders.stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.session.AccessTokens;
import in.medmate.pharmacy_server.identity.session.AccountDirectory;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.web.OrderTrackingService;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
@Profile({"local", "prod", "identity-it"})
public class OrderTrackHandler extends TextWebSocketHandler {

    static final String TIMER = "trackAuthTimer";
    static final String EXPIRY = "trackExpiry";
    static final String READY = "trackReady";

    private final AccessTokens tokens;
    private final AccountDirectory directory;
    private final OrderStore orders;
    private final OrderTrackingService tracking;
    private final OrderTrackHub hub;
    private final Clock clock;
    private final ObjectMapper json;
    private final ScheduledExecutorService timers = Executors.newScheduledThreadPool(2, task -> {
        Thread thread = new Thread(task, "order-track-auth");
        thread.setDaemon(true);
        return thread;
    });

    public OrderTrackHandler(
            AccessTokens tokens,
            AccountDirectory directory,
            OrderStore orders,
            OrderTrackingService tracking,
            OrderTrackHub hub,
            Clock clock,
            ObjectMapper json) {
        this.tokens = tokens;
        this.directory = directory;
        this.orders = orders;
        this.tracking = tracking;
        this.hub = hub;
        this.clock = clock;
        this.json = json;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        ScheduledFuture<?> timer =
                timers.schedule(() -> close(session, CloseStatus.POLICY_VIOLATION), 5, TimeUnit.SECONDS);
        session.getAttributes().put(TIMER, timer);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        JsonNode body;
        try {
            body = json.readTree(message.getPayload());
        } catch (IOException exception) {
            close(session, CloseStatus.BAD_DATA);
            return;
        }
        if (!Boolean.TRUE.equals(session.getAttributes().get(READY))) {
            if (!"auth".equals(body.path("type").asText())
                    || !accept(session, body.path("accessToken").asText(""))) {
                close(session, CloseStatus.POLICY_VIOLATION);
                return;
            }
            cancel(session, TIMER);
            session.getAttributes().put(READY, true);
            session.sendMessage(new TextMessage("{\"type\":\"ready\"}"));
            return;
        }
        if (!"subscribe".equals(body.path("type").asText())) {
            return;
        }
        UUID orderId = parse(body.path("orderId").asText(""));
        if (orderId == null) {
            close(session, CloseStatus.BAD_DATA);
            return;
        }
        OrderStore.OrderRow order = orders.find(orderId).orElse(null);
        AccountPrincipal actor = principal(session);
        if (order == null || !tracking.trackable(order, actor)) {
            close(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        hub.watch(session, order.riderAccountId(), orderId);
        session.sendMessage(new TextMessage("{\"type\":\"subscribed\",\"orderId\":\"" + orderId + "\"}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        cancel(session, TIMER);
        cancel(session, EXPIRY);
        hub.forget(session);
    }

    private boolean accept(WebSocketSession session, String token) {
        Instant now = clock.instant();
        UUID accountId = tokens.parse(token, now);
        Instant expiry = tokens.expiresAt(token, now);
        if (accountId == null || expiry == null) {
            return false;
        }
        AccountPrincipal principal = directory.load(accountId);
        if (principal == null
                || principal.disabled()
                || directory.ownerAccountDisabled(principal)
                || principal.accountType() != AccountType.CUSTOMER) {
            return false;
        }
        session.getAttributes().put("principal", principal);
        long delay = Math.max(0, Duration.between(now, expiry).toMillis());
        ScheduledFuture<?> timer = timers.schedule(() -> expire(session), delay, TimeUnit.MILLISECONDS);
        session.getAttributes().put(EXPIRY, timer);
        return true;
    }

    private void expire(WebSocketSession session) {
        try {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage("{\"type\":\"expired\"}"));
                session.close(CloseStatus.POLICY_VIOLATION);
            }
        } catch (IOException exception) {
            hub.forget(session);
        }
    }

    private void close(WebSocketSession session, CloseStatus status) {
        try {
            if (session.isOpen()) {
                session.close(status);
            }
        } catch (IOException exception) {
            hub.forget(session);
        }
    }

    private static UUID parse(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static AccountPrincipal principal(WebSocketSession session) {
        return (AccountPrincipal) session.getAttributes().get("principal");
    }

    private static void cancel(WebSocketSession session, String key) {
        Object timer = session.getAttributes().remove(key);
        if (timer instanceof ScheduledFuture<?> future) {
            future.cancel(false);
        }
    }
}
