package in.medmate.pharmacy.infrastructure.teamchat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.application.teamchat.TeamChatEvents;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.infrastructure.security.AccessTokenCodec;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.IOException;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class TeamChatSockets extends TextWebSocketHandler implements TeamChatEvents {

  private static final Logger log = LoggerFactory.getLogger(TeamChatSockets.class);
  private static final int SEND_MILLIS = 5_000;
  private static final int SEND_BYTES = 64 * 1024;

  private final AccessTokenCodec tokens;
  private final AccountDirectory accounts;
  private final ObjectMapper json;
  private final ConcurrentHashMap<String, Connection> connections = new ConcurrentHashMap<>();
  private final Executor deadline;

  @Autowired
  public TeamChatSockets(
      AccessTokenCodec tokens,
      AccountDirectory accounts,
      ObjectMapper json,
      @Value("${app.support.sign-in-seconds:10}") long signInSeconds) {
    this(
        tokens, accounts, json, CompletableFuture.delayedExecutor(signInSeconds, TimeUnit.SECONDS));
  }

  TeamChatSockets(
      AccessTokenCodec tokens, AccountDirectory accounts, ObjectMapper json, Executor deadline) {
    this.tokens = tokens;
    this.accounts = accounts;
    this.json = json;
    this.deadline = deadline;
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) {
    if (!accept(session, headerToken(session))) {
      deadline.execute(() -> dropStranger(session));
    }
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
    if (connections.containsKey(session.getId())) {
      return;
    }
    JsonNode body;
    try {
      body = json.readTree(message.getPayload());
    } catch (IOException exception) {
      session.close(CloseStatus.POLICY_VIOLATION);
      return;
    }
    if (!"auth".equals(body.path("type").asText())
        || !accept(session, body.path("accessToken").asText(""))) {
      session.close(CloseStatus.POLICY_VIOLATION);
    }
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    connections.remove(session.getId());
  }

  @Override
  public void messageCreated(UUID threadId, Object message, Collection<UUID> audience) {
    defer(() -> send("message.created", threadId, message, null, null, null, audience));
  }

  @Override
  public void messageUpdated(UUID threadId, Object message, Collection<UUID> audience) {
    defer(() -> send("message.updated", threadId, message, null, null, null, audience));
  }

  @Override
  public void messageRead(
      UUID threadId, UUID messageId, UUID accountId, Instant readAt, Collection<UUID> audience) {
    defer(() -> send("message.read", threadId, null, messageId, accountId, readAt, audience));
  }

  @Override
  public void threadUpdated(UUID threadId, Collection<UUID> audience) {
    defer(() -> send("thread.updated", threadId, null, null, null, null, audience));
  }

  @Override
  public void signedOut(UUID accountId) {
    defer(
        () ->
            connections.forEach(
                (id, connection) -> {
                  if (connection.principal.accountId().equals(accountId)) {
                    connections.remove(id);
                    close(connection.session);
                  }
                }));
  }

  private void send(
      String type,
      UUID threadId,
      Object message,
      UUID messageId,
      UUID accountId,
      Instant readAt,
      Collection<UUID> audience) {
    String payload;
    try {
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("type", type);
      body.put("threadId", threadId.toString());
      if (message != null) {
        body.put("message", message);
      }
      if (messageId != null) {
        body.put("messageId", messageId.toString());
      }
      if (accountId != null) {
        body.put("accountId", accountId.toString());
      }
      if (readAt != null) {
        body.put("readAt", readAt.toString());
      }
      payload = json.writeValueAsString(body);
    } catch (IOException exception) {
      return;
    }
    for (Connection connection : connections.values()) {
      if (!audience.contains(connection.principal.accountId())) {
        continue;
      }
      try {
        connection.session.sendMessage(new TextMessage(payload));
      } catch (IOException | RuntimeException exception) {
        connections.remove(connection.session.getId());
      }
    }
  }

  private void dropStranger(WebSocketSession session) {
    if (!connections.containsKey(session.getId())) {
      close(session);
    }
  }

  private static void close(WebSocketSession session) {
    try {
      session.close(CloseStatus.POLICY_VIOLATION);
    } catch (IOException exception) {
      log.debug("The socket was already gone", exception);
    }
  }

  private boolean accept(WebSocketSession session, String token) {
    Principal principal = principal(token);
    if (principal == null) {
      return false;
    }
    connections.put(
        session.getId(),
        new Connection(
            new ConcurrentWebSocketSessionDecorator(session, SEND_MILLIS, SEND_BYTES), principal));
    if (principal(token) == null) {
      connections.remove(session.getId());
      return false;
    }
    return true;
  }

  private Principal principal(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      AccessTokenCodec.AccessToken token = tokens.parse(raw);
      Principal principal = accounts.signedIn(token.accountId(), token.epoch());
      if (principal.disabled()
          || !principal.staff()
          || !StaffRight.TEAM_CHAT_USE.allows(principal)) {
        return null;
      }
      return principal;
    } catch (RuntimeException exception) {
      return null;
    }
  }

  private static String headerToken(WebSocketSession session) {
    String header = session.getHandshakeHeaders().getFirst(HttpHeaders.AUTHORIZATION);
    if (header == null || !header.startsWith("Bearer ")) {
      return null;
    }
    String raw = header.substring("Bearer ".length()).trim();
    return raw.isEmpty() ? null : raw;
  }

  private static void defer(Runnable job) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              job.run();
            }
          });
      return;
    }
    job.run();
  }

  private record Connection(WebSocketSession session, Principal principal) {}
}
