package in.medmate.pharmacy_server.orders.maps;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration
@Profile({"local", "prod", "identity-it"})
public class RoadMatrixConfiguration {

    @Bean
    RoadMatrix roadMatrix(Environment environment) {
        return new HttpRoadMatrix(environment.getProperty("medmate.maps.api-key", ""));
    }
}
