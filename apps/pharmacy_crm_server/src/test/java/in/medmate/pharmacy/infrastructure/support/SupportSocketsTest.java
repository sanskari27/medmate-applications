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
import java.net.URI;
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
  private final SupportSockets sockets = new SupportSockets(tokens, accounts, json);

  @Test
  void acceptsAHeaderOrAMessageAndDropsABrokenSend() throws Exception {
    UUID accountId = UUID.randomUUID();
    Principal admin =
        new Principal(accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of());
    when(tokens.parse("good")).thenReturn(accountId);
    when(accounts.load(accountId)).thenReturn(admin);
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
    when(fresh.getUri()).thenReturn(URI.create("ws://localhost/support"));
    sockets.afterConnectionEstablished(fresh);
    sockets.handleTextMessage(fresh, new TextMessage("{\"type\":\"ping\"}"));
    verify(fresh).close(CloseStatus.POLICY_VIOLATION);
    WebSocketSession authed = session("authed");
    when(authed.getHandshakeHeaders()).thenReturn(headers("Bearer "));
    when(authed.getUri()).thenReturn(URI.create("ws://localhost/support?accessToken="));
    sockets.afterConnectionEstablished(authed);
    sockets.handleTextMessage(
        authed, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"good\"}"));
    verify(authed, never()).close(any());
  }

  @Test
  void rejectsAMissingOrDisabledToken() throws Exception {
    WebSocketSession headerless = session("plain");
    when(headerless.getHandshakeHeaders()).thenReturn(new HttpHeaders());
    when(headerless.getUri()).thenReturn(URI.create("ws://localhost/support?a&foo=1"));
    sockets.afterConnectionEstablished(headerless);
    verify(headerless, never()).sendMessage(any());

    WebSocketSession query = session("query");
    when(query.getHandshakeHeaders()).thenReturn(headers("Basic nope"));
    when(query.getUri()).thenReturn(URI.create("ws://localhost/support?x=1&accessToken=good&y"));
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(accountId);
    when(accounts.load(accountId))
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
    when(late.getUri()).thenReturn(null);
    sockets.handleTextMessage(late, new TextMessage("{"));
    verify(late).close(CloseStatus.POLICY_VIOLATION);
    sockets.handleTextMessage(late, new TextMessage("{\"type\":\"auth\",\"accessToken\":\"\"}"));
    verify(late, org.mockito.Mockito.times(2)).close(CloseStatus.POLICY_VIOLATION);
  }

  @Test
  void waitsForTheTransactionBeforeSending() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(accountId);
    when(accounts.load(accountId))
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
    SupportSockets quiet = new SupportSockets(tokens, accounts, broken);
    UUID accountId = UUID.randomUUID();
    when(tokens.parse("good")).thenReturn(accountId);
    when(accounts.load(accountId))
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
