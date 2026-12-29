package in.medmate.pharmacy.infrastructure.teamchat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistration;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

class TeamChatStreamConfigTest {

  @Test
  void mapsTheTeamChatStream() {
    TeamChatSockets sockets = mock(TeamChatSockets.class);
    WebSocketHandlerRegistry registry = mock(WebSocketHandlerRegistry.class);
    WebSocketHandlerRegistration registration = mock(WebSocketHandlerRegistration.class);
    when(registry.addHandler(any(WebSocketHandler.class), eq("/team-chat/stream")))
        .thenReturn(registration);
    new TeamChatStreamConfig(sockets).registerWebSocketHandlers(registry);
    verify(registry).addHandler(sockets, "/team-chat/stream");
  }
}
