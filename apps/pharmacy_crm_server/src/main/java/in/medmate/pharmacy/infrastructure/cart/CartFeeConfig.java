package in.medmate.pharmacy.infrastructure.cart;

import in.medmate.pharmacy.application.cart.CartFees;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CartFeeProperties.class)
public class CartFeeConfig {

  @Bean
  CartFees cartFees(CartFeeProperties properties) {
    return new CartFees(
        properties.handling(),
        properties.platform(),
        properties.tax(),
        properties.cod(),
        properties.instant());
  }
}
