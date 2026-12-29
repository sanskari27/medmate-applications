package in.medmate.pharmacy.infrastructure.teamchat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.infrastructure.security.AccessTokenCodec;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class TeamChatSocketsTest {

  private final AccessTokenCodec tokens = mock(AccessTokenCodec.class);
  private final AccountDirectory accounts = mock(AccountDirectory.class);
  private final List<Runnable> waiting = new ArrayList<>();
  private final TeamChatSockets sockets =
      new TeamChatSockets(tokens, accounts, new ObjectMapper(), waiting::add);

  @Test
  void staffHearAMessageAndAPharmacySocketIsClosed() throws Exception {
    UUID accountId = UUID.randomUUID();
    Principal admin =
        new Principal(accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of());
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0)).thenReturn(admin);
    WebSocketSession session = session("desk");
    when(session.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(session);
    sockets.handleTextMessage(session, new TextMessage("{\"type\":\"ping\"}"));
    sockets.messageCreated(UUID.randomUUID(), java.util.Map.of("body", "hi"), List.of(accountId));
    sockets.messageUpdated(UUID.randomUUID(), java.util.Map.of("body", "edit"), List.of(accountId));
    sockets.messageRead(
        UUID.randomUUID(),
        UUID.randomUUID(),
        accountId,
        Instant.parse("2026-12-29T00:00:00Z"),
        List.of(accountId));
    sockets.threadUpdated(UUID.randomUUID(), List.of(accountId));
    sockets.messageCreated(UUID.randomUUID(), java.util.Map.of("body", "skip"), List.of());
    verify(session, org.mockito.Mockito.times(4)).sendMessage(any(TextMessage.class));

    UUID ownerId = UUID.randomUUID();
    when(tokens.parse("shop")).thenReturn(new AccessTokenCodec.AccessToken(ownerId, 0, null));
    when(accounts.signedIn(ownerId, 0))
        .thenReturn(new Principal(ownerId, AccountKind.PHARMACY_OWNER, UUID.randomUUID()));
    WebSocketSession shop = session("shop");
    when(shop.getHandshakeHeaders()).thenReturn(headers("Bearer shop"));
    sockets.afterConnectionEstablished(shop);
    sockets.handleTextMessage(
        shop, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"shop\"}"));
    verify(shop, atLeastOnce()).close(CloseStatus.POLICY_VIOLATION);
    sockets.afterConnectionClosed(session, CloseStatus.NORMAL);
    sockets.messageCreated(
        UUID.randomUUID(), java.util.Map.of("body", "later"), List.of(accountId));
    verify(session, org.mockito.Mockito.times(4)).sendMessage(any(TextMessage.class));
  }

  @Test
  void aSilentSocketIsDropped() throws Exception {
    WebSocketSession silent = session("silent");
    when(silent.getHandshakeHeaders()).thenReturn(new HttpHeaders());
    sockets.afterConnectionEstablished(silent);
    waiting.forEach(Runnable::run);
    verify(silent).close(CloseStatus.POLICY_VIOLATION);
    verify(silent, never()).sendMessage(any());

    WebSocketSession gone = session("gone");
    when(gone.getHandshakeHeaders()).thenReturn(headers("Basic nope"));
    doThrow(new IOException("gone")).when(gone).close(any());
    sockets.afterConnectionEstablished(gone);
    waiting.forEach(Runnable::run);

    WebSocketSession blank = session("blank");
    when(blank.getHandshakeHeaders()).thenReturn(headers("Bearer "));
    sockets.afterConnectionEstablished(blank);
    sockets.handleTextMessage(blank, new TextMessage("{"));
    verify(blank).close(CloseStatus.POLICY_VIOLATION);
    sockets.handleTextMessage(blank, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"\"}"));
    verify(blank, org.mockito.Mockito.times(2)).close(CloseStatus.POLICY_VIOLATION);
  }

  @Test
  void rejectsADisabledOrBrokenTokenAndEndsASignedOutSocket() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0))
        .thenReturn(
            new Principal(
                accountId, AccountKind.ADMIN, null, true, false, null, List.of(), List.of()));
    WebSocketSession disabled = session("disabled");
    when(disabled.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(disabled);

    when(tokens.parse("good")).thenThrow(new IllegalArgumentException("bad"));
    WebSocketSession broken = session("broken");
    when(broken.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(broken);
    org.mockito.Mockito.reset(tokens);
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    Principal admin =
        new Principal(accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of());
    when(accounts.signedIn(accountId, 0)).thenReturn(admin);
    WebSocketSession session = session("desk");
    when(session.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(session);
    sockets.signedOut(UUID.randomUUID());
    sockets.threadUpdated(UUID.randomUUID(), List.of(accountId));
    verify(session).sendMessage(any());
    doThrow(new IOException("gone")).when(session).close(any());
    sockets.signedOut(accountId);
    sockets.threadUpdated(UUID.randomUUID(), List.of(accountId));
    verify(session).sendMessage(any());

    when(accounts.signedIn(accountId, 0))
        .thenReturn(admin)
        .thenThrow(new IllegalStateException("ended"));
    WebSocketSession late = session("late");
    when(late.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(late);
    sockets.threadUpdated(UUID.randomUUID(), List.of(accountId));
    verify(late, never()).sendMessage(any());
  }

  @Test
  void waitsForTheTransactionAndIgnoresABrokenSendOrPayload() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0))
        .thenReturn(
            new Principal(
                accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
    WebSocketSession session = session("desk");
    when(session.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(session);
    TransactionSynchronizationManager.initSynchronization();
    try {
      sockets.threadUpdated(UUID.randomUUID(), List.of(accountId));
      verify(session, never()).sendMessage(any());
      TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
    verify(session).sendMessage(any());

    doThrow(new IOException("gone")).when(session).sendMessage(any());
    sockets.threadUpdated(UUID.randomUUID(), List.of(accountId));
    sockets.threadUpdated(UUID.randomUUID(), List.of(accountId));

    ObjectMapper broken = mock(ObjectMapper.class);
    when(broken.writeValueAsString(any())).thenThrow(new JsonMappingException(null, "bad"));
    TeamChatSockets quiet = new TeamChatSockets(tokens, accounts, broken, waiting::add);
    WebSocketSession quietSession = session("quiet");
    when(quietSession.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    quiet.afterConnectionEstablished(quietSession);
    quiet.threadUpdated(UUID.randomUUID(), List.of(accountId));
    verify(quietSession, never()).sendMessage(any());

    WebSocketSession authed = session("authed");
    when(authed.getHandshakeHeaders()).thenReturn(new HttpHeaders());
    sockets.afterConnectionEstablished(authed);
    sockets.handleTextMessage(
        authed, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"good\"}"));
    waiting.forEach(Runnable::run);
    verify(authed, never()).close(any());

    UUID staffId = UUID.randomUUID();
    when(tokens.parse("bare")).thenReturn(new AccessTokenCodec.AccessToken(staffId, 0, null));
    when(accounts.signedIn(staffId, 0))
        .thenReturn(
            new Principal(
                staffId,
                AccountKind.PLATFORM_STAFF,
                null,
                false,
                false,
                null,
                List.of(),
                List.of()));
    WebSocketSession bare = session("bare");
    when(bare.getHandshakeHeaders()).thenReturn(headers("Bearer bare"));
    sockets.afterConnectionEstablished(bare);
    sockets.handleTextMessage(bare, new TextMessage("{\"type\":\"ping\"}"));
    verify(bare, atLeastOnce()).close(CloseStatus.POLICY_VIOLATION);
  }

  private static WebSocketSession session(String id) {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.getId()).thenReturn(id);
    return session;
  }

  private static HttpHeaders headers(String authorization) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.AUTHORIZATION, authorization);
    return headers;
  }
}
