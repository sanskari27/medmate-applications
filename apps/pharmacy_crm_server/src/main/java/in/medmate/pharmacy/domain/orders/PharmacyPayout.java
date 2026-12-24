package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

/**
 * What the platform owes one pharmacy for one delivered order. The amounts never change. A return
 * or a correction is a {@link PayoutCorrection}.
 */
@Entity
@Table(name = "pharmacy_payout")
public class PharmacyPayout {

  @Id private UUID id;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal gross;

  /** Returns from before V57. A later one is an entry of its own. */
  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal returned;

  @Column(name = "commission_percent", nullable = false, precision = 5, scale = 2)
  private BigDecimal commissionPercent;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal commission;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal net;

  @Column(name = "delivered_at", nullable = false)
  private Instant deliveredAt;

  /** The payment that contains the order now, null while it is due. The queries set it. */
  @Column(name = "payment_id", insertable = false, updatable = false)
  private UUID paymentId;

  protected PharmacyPayout() {}

  /**
   * The rate is stored, so a later change does not rewrite old payouts.
   *
   * @param gross the goods without the discount that the shop bears
   */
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
    row.commission = row.commissionOn(row.gross);
    row.net = row.gross.subtract(row.commission);
    row.deliveredAt = deliveredAt;
    return row;
  }

  /** What the shop earns with these goods, after the commission. The only place that rounds. */
  public BigDecimal earned(BigDecimal goods) {
    return goods.subtract(commissionOn(goods));
  }

  private BigDecimal commissionOn(BigDecimal goods) {
    return goods
        .multiply(commissionPercent)
        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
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

  public Instant getDeliveredAt() {
    return deliveredAt;
  }

  public UUID getPaymentId() {
    return paymentId;
  }
}
