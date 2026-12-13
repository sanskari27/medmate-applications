package in.medmate.pharmacy.infrastructure.support;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class SupportStreamConfig implements WebSocketConfigurer {

  private final SupportSockets sockets;

  public SupportStreamConfig(SupportSockets sockets) {
    this.sockets = sockets;
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(sockets, "/support/stream").setAllowedOriginPatterns("*");
  }
}
