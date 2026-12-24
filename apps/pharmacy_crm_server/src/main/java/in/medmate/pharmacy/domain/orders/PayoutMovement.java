package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** One line of the statement of a shop. A view: V58 defines it. */
@Entity
@Immutable
@Table(name = "payout_movement")
public class PayoutMovement {

  @Id private UUID id;

  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  private Instant at;

  @Column(columnDefinition = "text")
  private String kind;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "payment_id")
  private UUID paymentId;

  private BigDecimal goods;

  private BigDecimal discount;

  private BigDecimal returned;

  private BigDecimal commission;

  private BigDecimal correction;

  private BigDecimal amount;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String reference;

  @Column(name = "paid_on")
  private LocalDate paidOn;

  protected PayoutMovement() {}

  public UUID getId() {
    return id;
  }

  public Instant getAt() {
    return at;
  }

  public String getKind() {
    return kind;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public UUID getPaymentId() {
    return paymentId;
  }

  public BigDecimal getGoods() {
    return goods;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public BigDecimal getReturned() {
    return returned;
  }

  public BigDecimal getCommission() {
    return commission;
  }

  public BigDecimal getCorrection() {
    return correction;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getReference() {
    return reference;
  }

  public LocalDate getPaidOn() {
    return paidOn;
  }
}
