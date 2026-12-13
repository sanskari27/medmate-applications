package in.medmate.pharmacy.infrastructure.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.orders.CustomerOrderService;
import in.medmate.pharmacy.application.orders.OrderViews.TrackView;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class OrderTrackHandlerTest {

  @Test
  void subscribedSessionReceivesOneSnapshot() throws Exception {
    CustomerOrderService orders = mock(CustomerOrderService.class);
    ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    OrderTrackHandler handler = new OrderTrackHandler(orders, json);
    UUID orderId = UUID.randomUUID();
    TrackView snapshot = new TrackView(null, null);
    when(orders.track(orderId)).thenReturn(snapshot);
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.getUri()).thenReturn(URI.create("ws://localhost/orders/track?orderId=" + orderId));
    handler.afterConnectionEstablished(session);
    ArgumentCaptor<TextMessage> message = ArgumentCaptor.forClass(TextMessage.class);
    verify(session).sendMessage(message.capture());
    assertThat(message.getValue().getPayload()).isEqualTo(json.writeValueAsString(snapshot));
    when(session.getUri()).thenReturn(null);
    handler.afterConnectionEstablished(session);
    when(session.getUri()).thenReturn(URI.create("ws://localhost/orders/track"));
    handler.afterConnectionEstablished(session);
    when(session.getUri()).thenReturn(URI.create("ws://localhost/orders/track?orderId="));
    handler.afterConnectionEstablished(session);
    when(session.getUri()).thenReturn(URI.create("ws://localhost/orders/track?orderId=nope"));
    handler.afterConnectionEstablished(session);
    when(orders.track(orderId)).thenThrow(ApiException.notFound("missing"));
    when(session.getUri()).thenReturn(URI.create("ws://localhost/orders/track?orderId=" + orderId));
    handler.afterConnectionEstablished(session);
    verify(session, org.mockito.Mockito.atLeastOnce()).close(CloseStatus.POLICY_VIOLATION);
  }
}
