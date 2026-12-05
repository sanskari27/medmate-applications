package in.medmate.pharmacy_server.orders.stream;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;

@Configuration
@Profile({"local", "prod", "identity-it"})
@EnableWebSocket
public class OrderTrackConfiguration {

    @Bean
    WebSocketConfigurer orderTrack(OrderTrackHandler handler) {
        return registry -> registry.addHandler(handler, "/orders/track").setAllowedOriginPatterns("*");
    }
}
