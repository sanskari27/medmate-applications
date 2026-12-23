package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

/** What the platform owes one pharmacy for one delivered order. */
@Entity
@Table(name = "pharmacy_payout")
public class PharmacyPayout {

  public static final String DUE = "due";
  public static final String PAID = "paid";

  @Id private UUID id;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal gross;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal returned;

  @Column(name = "commission_percent", nullable = false, precision = 5, scale = 2)
  private BigDecimal commissionPercent;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal commission;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal net;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "delivered_at", nullable = false)
  private Instant deliveredAt;

  @Column(name = "paid_at")
  private Instant paidAt;

  @Column(name = "paid_by")
  private UUID paidBy;

  @Column(columnDefinition = "text")
  private String reference;

  protected PharmacyPayout() {}

  /** The rate is stored, so a later change does not rewrite old payouts. */
  public static PharmacyPayout due(
      UUID orderId,
      UUID pharmacyId,
      BigDecimal gross,
      BigDecimal commissionPercent,
      Instant deliveredAt) {
    PharmacyPayout row = new PharmacyPayout();
    row.id = UUID.randomUUID();
    row.orderId = orderId;
    row.pharmacyId = pharmacyId;
    row.gross = gross.setScale(2, RoundingMode.HALF_UP);
    row.returned = BigDecimal.ZERO.setScale(2);
    row.commissionPercent = commissionPercent;
    row.status = DUE;
    row.deliveredAt = deliveredAt;
    row.total();
    return row;
  }

  public void giveBack(BigDecimal amount) {
    returned = returned.add(amount).min(gross);
    total();
  }

  public void pay(UUID actorId, String reference, Instant now) {
    this.status = PAID;
    this.paidBy = actorId;
    this.reference = reference;
    this.paidAt = now;
  }

  private void total() {
    BigDecimal kept = gross.subtract(returned);
    commission =
        kept.multiply(commissionPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    net = kept.subtract(commission);
  }

  public UUID getId() {
    return id;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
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

  public BigDecimal getNet() {
    return net;
  }

  public String getStatus() {
    return status;
  }

  public Instant getDeliveredAt() {
    return deliveredAt;
  }

  public Instant getPaidAt() {
    return paidAt;
  }

  public String getReference() {
    return reference;
  }
}
