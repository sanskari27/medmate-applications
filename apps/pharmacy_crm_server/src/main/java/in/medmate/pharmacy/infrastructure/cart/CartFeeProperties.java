package in.medmate.pharmacy.infrastructure.cart;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.cart.fees")
public record CartFeeProperties(
    BigDecimal handling, BigDecimal platform, BigDecimal tax, BigDecimal cod, BigDecimal instant) {

  public CartFeeProperties {
    handling = money(handling, "5.00");
    platform = money(platform, "10.00");
    tax = money(tax, "0.00");
    cod = money(cod, "0.00");
    instant = money(instant, "25.00");
  }

  private static BigDecimal money(BigDecimal value, String fallback) {
    if (value == null) {
      return new BigDecimal(fallback);
    }
    return value;
  }
}
