package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** One fixed amount for a shop, with all that explains it. A view: V58 defines it. */
@Entity
@Immutable
@Table(name = "payout_entry")
public class PayoutEntry {

  /** The order itself. The other kinds are those of a {@link PayoutCorrection}. */
  public static final String ORDER = "order";

  @Id private UUID id;

  @Column(columnDefinition = "text")
  private String kind;

  @Column(name = "payout_id")
  private UUID payoutId;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  private BigDecimal goods;

  private BigDecimal discount;

  @Column(name = "medmate_discount")
  private BigDecimal medmateDiscount;

  private BigDecimal returned;

  private BigDecimal commission;

  private BigDecimal correction;

  private BigDecimal amount;

  @Column(name = "delivered_at")
  private Instant deliveredAt;

  private Instant at;

  @Column(name = "payment_id")
  private UUID paymentId;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "approval_id")
  private UUID approvalId;

  @Column(name = "corrects_id")
  private UUID correctsId;

  private boolean held;

  protected PayoutEntry() {}

  public UUID getId() {
    return id;
  }

  public String getKind() {
    return kind;
  }

  public UUID getPayoutId() {
    return payoutId;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public boolean isHeld() {
    return held;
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

  public Instant getDeliveredAt() {
    return deliveredAt;
  }

  public Instant getAt() {
    return at;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getNote() {
    return note;
  }

  public UUID getApprovalId() {
    return approvalId;
  }
}
