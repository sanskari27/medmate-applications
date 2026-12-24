package in.medmate.pharmacy.domain.approvals;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One action that waits for a second person, or did. */
@Entity
@Table(name = "approval_request")
public class ApprovalRequest {

  public static final String WAITING = "waiting";
  public static final String APPROVED = "approved";
  public static final String REJECTED = "rejected";
  public static final String WITHDRAWN = "withdrawn";
  public static final String EXPIRED = "expired";
  public static final String FAILED = "failed";

  /** The record that the action changes. */
  public record Target(String type, String id) {}

  /** Who gets the money: a rider, a pharmacy or a customer. */
  public record Receiver(String type, UUID id, BigDecimal amount) {}

  @Id private UUID id;

  @Column(nullable = false, length = 40)
  private String type;

  @Column(nullable = false, length = 10)
  private String state;

  @Column(name = "target_type", nullable = false, length = 40)
  private String targetType;

  @Column(name = "target_id", nullable = false, length = 80)
  private String targetId;

  @Column(name = "receiver_type", length = 20)
  private String receiverType;

  @Column(name = "receiver_id")
  private UUID receiverId;

  @Column(precision = 12, scale = 2)
  private BigDecimal amount;

  // Not converted here, so that one unreadable row does not stop the list or the job.
  @Column(nullable = false, columnDefinition = "text")
  private String saved;

  @Column(nullable = false, columnDefinition = "text")
  private String reason;

  @Column(name = "asked_by", nullable = false)
  private UUID askedBy;

  @Column(name = "asked_at", nullable = false)
  private Instant askedAt;

  @Column(name = "single_admin", nullable = false)
  private boolean singleAdmin;

  @Column(name = "decided_by")
  private UUID decidedBy;

  @Column(name = "decided_at")
  private Instant decidedAt;

  @Column(columnDefinition = "text")
  private String note;

  protected ApprovalRequest() {}

  /**
   * @param receiver null for an action that pays nobody
   * @param saved encrypted
   */
  public ApprovalRequest(
      String type,
      Target target,
      Receiver receiver,
      String saved,
      String reason,
      UUID askedBy,
      boolean singleAdmin,
      Instant now) {
    this.id = UUID.randomUUID();
    this.type = type;
    this.state = WAITING;
    this.targetType = target.type();
    this.targetId = target.id();
    if (receiver != null) {
      this.receiverType = receiver.type();
      this.receiverId = receiver.id();
      this.amount = receiver.amount();
    }
    this.saved = saved;
    this.reason = reason;
    this.askedBy = askedBy;
    this.singleAdmin = singleAdmin;
    this.askedAt = now;
  }

  /**
   * @param decidedBy null when the time is over or the only admin had to wait
   */
  public void close(String state, UUID decidedBy, String note, Instant now) {
    this.state = state;
    this.decidedBy = decidedBy;
    this.decidedAt = now;
    this.note = note;
    this.singleAdmin = singleAdmin && decidedBy == null;
  }

  /** There is a second admin now, so this request waits for a person. */
  public void needsSecondPerson() {
    this.singleAdmin = false;
  }

  public Instant expiresAt() {
    return askedAt.plus(ApprovalRules.EXPIRES_AFTER);
  }

  /** When the action runs without a second person. Null in all other cases. */
  public Instant runsAt() {
    return singleAdmin ? askedAt.plus(ApprovalRules.ONLY_ADMIN_WAITS) : null;
  }

  public boolean waiting() {
    return WAITING.equals(state);
  }

  public UUID getId() {
    return id;
  }

  public String getType() {
    return type;
  }

  public String getState() {
    return state;
  }

  public String getTargetType() {
    return targetType;
  }

  public String getTargetId() {
    return targetId;
  }

  public String getReceiverType() {
    return receiverType;
  }

  public UUID getReceiverId() {
    return receiverId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getSaved() {
    return saved;
  }

  public String getReason() {
    return reason;
  }

  public UUID getAskedBy() {
    return askedBy;
  }

  public Instant getAskedAt() {
    return askedAt;
  }

  public boolean isSingleAdmin() {
    return singleAdmin;
  }

  public UUID getDecidedBy() {
    return decidedBy;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public String getNote() {
    return note;
  }
}
