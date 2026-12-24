package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Keeps one order, or everything of a shop, out of new payments until somebody releases it. */
@Entity
@Table(name = "payout_hold")
public class PayoutHold {

  public static final String STAFF = "staff";

  /** The pharmacy was locked. Unlocking it does not end the hold. */
  public static final String LOCK = "lock";

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "payout_id")
  private UUID payoutId;

  @Column(nullable = false, columnDefinition = "text")
  private String source;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(nullable = false)
  private boolean strict;

  @Column(name = "set_by")
  private UUID setBy;

  @Column(name = "set_at", nullable = false)
  private Instant setAt;

  @Column(name = "released_by")
  private UUID releasedBy;

  @Column(name = "released_at")
  private Instant releasedAt;

  @Column(name = "release_reason", columnDefinition = "text")
  private String releaseReason;

  @Column(name = "release_approval_id")
  private UUID releaseApprovalId;

  protected PayoutHold() {}

  /**
   * @param payoutId null for the whole shop
   * @param strict compliance or an admin set it, so its release needs a second person
   */
  public PayoutHold(
      UUID pharmacyId,
      UUID payoutId,
      String source,
      String reasonCode,
      String note,
      boolean strict,
      UUID setBy,
      Instant now) {
    this.id = UUID.randomUUID();
    this.pharmacyId = pharmacyId;
    this.payoutId = payoutId;
    this.source = source;
    this.reasonCode = reasonCode;
    this.note = note;
    this.strict = strict;
    this.setBy = setBy;
    this.setAt = now;
  }

  /**
   * @param approvalId null when one person could release it
   */
  public void release(UUID by, String reason, UUID approvalId, Instant now) {
    this.releasedBy = by;
    this.releaseReason = reason;
    this.releaseApprovalId = approvalId;
    this.releasedAt = now;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public UUID getPayoutId() {
    return payoutId;
  }

  public String getSource() {
    return source;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getNote() {
    return note;
  }

  public boolean isStrict() {
    return strict;
  }

  public UUID getSetBy() {
    return setBy;
  }

  public Instant getSetAt() {
    return setAt;
  }

  public UUID getReleasedBy() {
    return releasedBy;
  }

  public Instant getReleasedAt() {
    return releasedAt;
  }

  public String getReleaseReason() {
    return releaseReason;
  }
}
