package in.medmate.pharmacy.infrastructure.teamchat;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
public class TeamChatStreamConfig implements WebSocketConfigurer {

  private final TeamChatSockets sockets;

  public TeamChatStreamConfig(TeamChatSockets sockets) {
    this.sockets = sockets;
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(sockets, "/team-chat/stream").setAllowedOriginPatterns("*");
  }
}
