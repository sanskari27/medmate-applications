package in.medmate.pharmacy.infrastructure.orders;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.orders.CustomerOrderService;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.net.URI;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class OrderTrackHandler extends TextWebSocketHandler {

  private final CustomerOrderService orders;
  private final ObjectMapper json;

  public OrderTrackHandler(CustomerOrderService orders, ObjectMapper json) {
    this.orders = orders;
    this.json = json;
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws IOException {
    UUID orderId = orderId(session.getUri());
    if (orderId == null) {
      session.close(CloseStatus.POLICY_VIOLATION);
      return;
    }
    try {
      session.sendMessage(new TextMessage(json.writeValueAsString(orders.track(orderId))));
    } catch (ApiException exception) {
      session.close(CloseStatus.POLICY_VIOLATION);
    }
  }

  static UUID orderId(URI uri) {
    if (uri == null) {
      return null;
    }
    String raw = UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("orderId");
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      return null;
    }
  }
}
