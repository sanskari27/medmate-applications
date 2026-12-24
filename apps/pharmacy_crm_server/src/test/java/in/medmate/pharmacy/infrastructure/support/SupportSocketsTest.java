package in.medmate.pharmacy.infrastructure.support;

import static org.mockito.ArgumentMatchers.any;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class SupportSocketsTest {

  private final AccessTokenCodec tokens = mock(AccessTokenCodec.class);
  private final AccountDirectory accounts = mock(AccountDirectory.class);
  private final ObjectMapper json = new ObjectMapper();
  private final List<Runnable> waiting = new ArrayList<>();
  private final SupportSockets sockets = new SupportSockets(tokens, accounts, json, waiting::add);

  @Test
  void acceptsAHeaderOrAMessageAndDropsABrokenSend() throws Exception {
    UUID accountId = UUID.randomUUID();
    Principal admin =
        new Principal(accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of());
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0)).thenReturn(admin);
    WebSocketSession session = session("desk");
    when(session.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(session);
    sockets.handleTextMessage(session, new TextMessage("{\"type\":\"ping\"}"));
    sockets.caseUpdated(UUID.randomUUID(), UUID.randomUUID(), accountId);
    verify(session).sendMessage(any(TextMessage.class));

    doThrow(new IOException("gone")).when(session).sendMessage(any());
    sockets.messageCreated(UUID.randomUUID(), null, accountId);
    sockets.afterConnectionClosed(session, CloseStatus.NORMAL);
    sockets.caseUpdated(UUID.randomUUID(), null, accountId);
    verify(session, org.mockito.Mockito.times(2)).sendMessage(any());
    sockets.caseUpdated(UUID.randomUUID(), UUID.randomUUID(), null);

    WebSocketSession fresh = session("fresh");
    when(fresh.getHandshakeHeaders()).thenReturn(new HttpHeaders());
    sockets.afterConnectionEstablished(fresh);
    sockets.handleTextMessage(fresh, new TextMessage("{\"type\":\"ping\"}"));
    verify(fresh).close(CloseStatus.POLICY_VIOLATION);
    WebSocketSession authed = session("authed");
    when(authed.getHandshakeHeaders()).thenReturn(headers("Bearer "));
    sockets.afterConnectionEstablished(authed);
    sockets.handleTextMessage(
        authed, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"good\"}"));
    verify(authed, never()).close(any());
  }

  @Test
  void aSocketThatDoesNotSignInIsClosed() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0))
        .thenReturn(
            new Principal(
                accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
    WebSocketSession silent = session("silent");
    when(silent.getHandshakeHeaders()).thenReturn(headers("Basic nope"));
    WebSocketSession gone = session("gone");
    when(gone.getHandshakeHeaders()).thenReturn(headers("Basic nope"));
    doThrow(new IOException("gone")).when(gone).close(any());
    WebSocketSession signedIn = session("signed-in");
    when(signedIn.getHandshakeHeaders()).thenReturn(new HttpHeaders());
    sockets.afterConnectionEstablished(silent);
    sockets.afterConnectionEstablished(gone);
    sockets.afterConnectionEstablished(signedIn);
    sockets.handleTextMessage(
        signedIn, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"good\"}"));
    waiting.forEach(Runnable::run);
    verify(silent).close(CloseStatus.POLICY_VIOLATION);
    verify(signedIn, never()).close(any());
  }

  @Test
  void rejectsAMissingOrDisabledToken() throws Exception {
    WebSocketSession headerless = session("plain");
    when(headerless.getHandshakeHeaders()).thenReturn(new HttpHeaders());
    sockets.afterConnectionEstablished(headerless);
    verify(headerless, never()).sendMessage(any());

    WebSocketSession query = session("query");
    when(query.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0))
        .thenReturn(
            new Principal(
                accountId, AccountKind.ADMIN, null, true, false, null, List.of(), List.of()));
    sockets.afterConnectionEstablished(query);

    when(tokens.parse("good")).thenThrow(new IllegalArgumentException("bad"));
    WebSocketSession broken = session("broken");
    when(broken.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(broken);

    WebSocketSession late = session("late");
    when(late.getHandshakeHeaders()).thenReturn(new HttpHeaders());
    sockets.handleTextMessage(late, new TextMessage("{"));
    verify(late).close(CloseStatus.POLICY_VIOLATION);
    sockets.handleTextMessage(late, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"\"}"));
    verify(late, org.mockito.Mockito.times(2)).close(CloseStatus.POLICY_VIOLATION);
  }

  /** 01 ACC-4: a live connection does not outlast the access. */
  @Test
  void endsTheConnectionOfSomebodyWhoIsSignedOut() throws Exception {
    UUID accountId = UUID.randomUUID();
    Principal admin = new Principal(accountId, AccountKind.ADMIN, null);
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0)).thenReturn(admin);
    WebSocketSession session = session("desk");
    when(session.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(session);
    sockets.signedOut(UUID.randomUUID());
    sockets.caseUpdated(UUID.randomUUID(), null, null);
    verify(session).sendMessage(any());
    sockets.signedOut(accountId);
    sockets.caseUpdated(UUID.randomUUID(), null, null);
    verify(session).sendMessage(any());

    // The access ends while the connection is being accepted.
    when(accounts.signedIn(accountId, 0))
        .thenReturn(admin)
        .thenThrow(new IllegalStateException("ended"));
    WebSocketSession late = session("late");
    when(late.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(late);
    sockets.caseUpdated(UUID.randomUUID(), null, null);
    verify(late, never()).sendMessage(any());
  }

  @Test
  void waitsForTheTransactionBeforeSending() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0))
        .thenReturn(
            new Principal(
                accountId, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of()));
    WebSocketSession session = session("customer");
    when(session.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    sockets.afterConnectionEstablished(session);
    TransactionSynchronizationManager.initSynchronization();
    try {
      sockets.caseUpdated(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
      verify(session, never()).sendMessage(any());
      TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void ignoresAPayloadThatCannotBeWritten() throws Exception {
    ObjectMapper broken = mock(ObjectMapper.class);
    when(broken.writeValueAsString(any())).thenThrow(new JsonMappingException(null, "bad"));
    SupportSockets quiet = new SupportSockets(tokens, accounts, broken, waiting::add);
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 0, null));
    when(accounts.signedIn(accountId, 0))
        .thenReturn(
            new Principal(
                accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
    WebSocketSession session = session("quiet");
    when(session.getHandshakeHeaders()).thenReturn(headers("Bearer good"));
    quiet.afterConnectionEstablished(session);
    quiet.caseUpdated(UUID.randomUUID(), null, accountId);
    verify(session, never()).sendMessage(any());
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
