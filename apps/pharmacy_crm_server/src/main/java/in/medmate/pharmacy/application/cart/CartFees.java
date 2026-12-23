package in.medmate.pharmacy.application.cart;

import java.math.BigDecimal;

public class CartFees {

  private final BigDecimal handling;
  private final BigDecimal platform;
  private final BigDecimal tax;
  private final BigDecimal cod;
  private final BigDecimal instant;
  private final boolean online;
  private final BigDecimal codLimit;

  public CartFees(
      BigDecimal handling,
      BigDecimal platform,
      BigDecimal tax,
      BigDecimal cod,
      BigDecimal instant,
      boolean online,
      BigDecimal codLimit) {
    this.handling = handling;
    this.platform = platform;
    this.tax = tax;
    this.cod = cod;
    this.instant = instant;
    this.online = online;
    this.codLimit = codLimit;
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

  /** Card and UPI, which need a real payment gateway. */
  public boolean online() {
    return online;
  }

  /** No rider may carry more cash than this, so a larger order would never be delivered. */
  public BigDecimal codLimit() {
    return codLimit;
  }
}
