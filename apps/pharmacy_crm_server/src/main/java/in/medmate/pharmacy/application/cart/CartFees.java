package in.medmate.pharmacy.application.cart;

import java.math.BigDecimal;

public class CartFees {

  private final BigDecimal handling;
  private final BigDecimal platform;
  private final BigDecimal tax;
  private final BigDecimal cod;
  private final BigDecimal instant;

  public CartFees(
      BigDecimal handling,
      BigDecimal platform,
      BigDecimal tax,
      BigDecimal cod,
      BigDecimal instant) {
    this.handling = handling;
    this.platform = platform;
    this.tax = tax;
    this.cod = cod;
    this.instant = instant;
  }

  public BigDecimal handling() {
    return handling;
  }

  public BigDecimal platform() {
    return platform;
  }

  public BigDecimal tax() {
    return tax;
  }

  public BigDecimal cod() {
    return cod;
  }

  public BigDecimal instant() {
    return instant;
  }
}
