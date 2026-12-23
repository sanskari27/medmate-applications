package in.medmate.pharmacy.infrastructure.cart;

import in.medmate.pharmacy.application.cart.CartFees;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CartFeeProperties.class)
public class CartFeeConfig {

  @Bean
  CartFees cartFees(
      CartFeeProperties properties,
      @Value("${app.payments.online-enabled:false}") boolean online,
      @Value("${app.dispatch.cash-limit:5000}") BigDecimal codLimit) {
    return new CartFees(
        properties.handling(),
        properties.platform(),
        properties.tax(),
        properties.cod(),
        properties.instant(),
        online,
        codLimit);
  }
}
