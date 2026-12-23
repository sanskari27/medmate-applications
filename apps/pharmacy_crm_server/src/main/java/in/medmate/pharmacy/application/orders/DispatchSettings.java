package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.domain.orders.OrderRules;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DispatchSettings {

  private final double nearKm;
  private final double wideKm;
  private final int offerSeconds;
  private final int limit;
  private final BigDecimal cashLimit;

  public DispatchSettings(
      @Value("${app.dispatch.near-km:8}") double nearKm,
      @Value("${app.dispatch.wide-km:15}") double wideKm,
      @Value("${app.dispatch.offer-seconds:45}") int offerSeconds,
      @Value("${app.dispatch.limit:8}") int limit,
      @Value("${app.dispatch.cash-limit:5000}") BigDecimal cashLimit) {
    this.nearKm = nearKm;
    this.wideKm = wideKm;
    this.offerSeconds = offerSeconds;
    this.limit = limit;
    this.cashLimit = cashLimit;
  }

  public double nearKm() {
    return nearKm;
  }

  public double wideKm() {
    return wideKm;
  }

  public int offerSeconds() {
    return offerSeconds;
  }

  public int limit() {
    return limit;
  }

  public BigDecimal cashLimit() {
    return cashLimit;
  }

  public double radius(String wave) {
    if (OrderRules.NEAR.equals(wave)) {
      return nearKm;
    }
    return wideKm;
  }
}
