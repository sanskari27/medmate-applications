package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** One admin stopped another one alone. It ends by itself, or a second person makes it final. */
@Entity
@Table(name = "admin_suspension")
public class AdminSuspension {

  public static final Duration LASTS = Duration.ofHours(24);

  /** The same admin cannot suspend the same person again before this time is over. */
  public static final Duration AGAIN_AFTER = Duration.ofDays(7);

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "suspended_by", nullable = false)
  private UUID suspendedBy;

  @Column(name = "suspended_at", nullable = false)
  private Instant suspendedAt;

  @Column(nullable = false)
  private Instant until;

  @Column(name = "reason_code", nullable = false, length = 40)
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "confirmed_at")
  private Instant confirmedAt;

  @Column(name = "confirmed_by")
  private UUID confirmedBy;

  protected AdminSuspension() {}

  public AdminSuspension(
      UUID accountId, UUID suspendedBy, String reasonCode, String note, Instant now) {
    this.id = UUID.randomUUID();
    this.accountId = accountId;
    this.suspendedBy = suspendedBy;
    this.reasonCode = reasonCode;
    this.note = note;
    this.suspendedAt = now;
    this.until = now.plus(LASTS);
  }

  /**
   * @param by null for the person who controls the server
   */
  public void confirm(UUID by, Instant now) {
    this.confirmedAt = now;
    this.confirmedBy = by;
  }

  public UUID getSuspendedBy() {
    return suspendedBy;
  }

  public Instant getSuspendedAt() {
    return suspendedAt;
  }

  public Instant getUntil() {
    return until;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getNote() {
    return note;
  }
}
