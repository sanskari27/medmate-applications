package in.medmate.pharmacy.infrastructure.orders;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class OrderTrackSocket implements WebSocketConfigurer {

  private final OrderTrackHandler handler;

  public OrderTrackSocket(OrderTrackHandler handler) {
    this.handler = handler;
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(handler, "/orders/track").setAllowedOriginPatterns("*");
  }
}
