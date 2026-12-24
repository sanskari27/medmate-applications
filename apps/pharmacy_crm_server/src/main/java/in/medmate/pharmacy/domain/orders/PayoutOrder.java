package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** One order of a shop with everything that is settled together with it. A view: V58 defines it. */
@Entity
@Immutable
@Table(name = "payout_order")
public class PayoutOrder {

  @Id private UUID id;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(name = "delivered_at")
  private Instant deliveredAt;

  @Column(name = "payment_id")
  private UUID paymentId;

  private BigDecimal goods;

  private BigDecimal discount;

  @Column(name = "medmate_discount")
  private BigDecimal medmateDiscount;

  private BigDecimal gross;

  private BigDecimal returned;

  private BigDecimal commission;

  private BigDecimal correction;

  private BigDecimal net;

  private BigDecimal later;

  @Column(name = "payment_status", columnDefinition = "text")
  private String paymentStatus;

  @Column(name = "paid_at")
  private Instant paidAt;

  @Column(columnDefinition = "text")
  private String reference;

  private boolean held;

  protected PayoutOrder() {}

  public UUID getId() {
    return id;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public Instant getDeliveredAt() {
    return deliveredAt;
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

  public BigDecimal getMedmateDiscount() {
    return medmateDiscount;
  }

  public BigDecimal getGross() {
    return gross;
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

  public BigDecimal getNet() {
    return net;
  }

  public BigDecimal getLater() {
    return later;
  }

  public String getPaymentStatus() {
    return paymentStatus;
  }

  public Instant getPaidAt() {
    return paidAt;
  }

  public String getReference() {
    return reference;
  }

  public boolean isHeld() {
    return held;
  }
}
