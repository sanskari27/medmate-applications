package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * An amount for a shop beside the one of the order: a return, or a correction that two people
 * agreed on. It never changes. The next payment contains it, plus or minus.
 */
@Entity
@Table(name = "payout_correction")
public class PayoutCorrection {

  public static final String RETURN = "return";
  public static final String MANUAL = "manual";

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "payout_id", nullable = false)
  private UUID payoutId;

  /** The correction that this one takes back, null for a correction of the order. */
  @Column(name = "corrects_id")
  private UUID correctsId;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal returned;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "approval_id")
  private UUID approvalId;

  protected PayoutCorrection() {}

  private PayoutCorrection(PharmacyPayout payout, String kind, BigDecimal amount, Instant now) {
    this.id = UUID.randomUUID();
    this.pharmacyId = payout.getPharmacyId();
    this.payoutId = payout.getId();
    this.kind = kind;
    this.amount = amount;
    this.returned = BigDecimal.ZERO.setScale(2);
    this.createdAt = now;
  }

  /**
   * Many returns take back the same paisa as one return of everything, because each one is the
   * difference of two rounded sums.
   *
   * @param before the worth of the goods that came back earlier
   * @param worth of the goods that come back now
   */
  public static PayoutCorrection goods(
      PharmacyPayout payout, BigDecimal before, BigDecimal worth, Instant now) {
    BigDecimal kept = payout.getGross().subtract(before);
    PayoutCorrection row =
        new PayoutCorrection(
            payout, RETURN, payout.earned(kept.subtract(worth)).subtract(payout.earned(kept)), now);
    row.returned = worth;
    return row;
  }

  /**
   * @param correctsId an earlier correction of the same order, or null
   */
  public static PayoutCorrection manual(
      PharmacyPayout payout,
      UUID correctsId,
      BigDecimal amount,
      String reasonCode,
      String note,
      UUID by,
      UUID approvalId,
      Instant now) {
    PayoutCorrection row = new PayoutCorrection(payout, MANUAL, amount, now);
    row.correctsId = correctsId;
    row.reasonCode = reasonCode;
    row.note = note;
    row.createdBy = by;
    row.approvalId = approvalId;
    return row;
  }

  public UUID getPayoutId() {
    return payoutId;
  }

  public String getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public BigDecimal getReturned() {
    return returned;
  }
}
