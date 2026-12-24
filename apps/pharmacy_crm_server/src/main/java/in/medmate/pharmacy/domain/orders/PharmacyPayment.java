package in.medmate.pharmacy.domain.orders;

import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One transfer to one pharmacy. Its entries and its total are fixed when it is prepared. The
 * database refuses every step that is not in document 12, also when somebody writes to it by hand.
 */
@Entity
@Table(name = "pharmacy_payment")
public class PharmacyPayment {

  public static final String PREPARED = "prepared";
  public static final String APPROVED = "approved";
  public static final String SENT = "sent";
  public static final String PAID = "paid";
  public static final String WITHDRAWN = "withdrawn";
  public static final String FAILED = "failed";

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal total;

  @Column(nullable = false)
  private boolean imported;

  @Column(name = "bank_change_id")
  private UUID bankChangeId;

  @Column(name = "prepared_by")
  private UUID preparedBy;

  @Column(name = "prepared_at", nullable = false)
  private Instant preparedAt;

  @Column(name = "second_person", nullable = false)
  private boolean secondPerson;

  @Column(name = "approval_id")
  private UUID approvalId;

  @Column(name = "approved_at")
  private Instant approvedAt;

  @Column(name = "sent_by")
  private UUID sentBy;

  @Column(name = "sent_at")
  private Instant sentAt;

  @Column(name = "paid_by")
  private UUID paidBy;

  @Column(name = "paid_at")
  private Instant paidAt;

  @Column(name = "paid_on")
  private LocalDate paidOn;

  @Column(columnDefinition = "text")
  private String reference;

  @Column(name = "withdrawn_by")
  private UUID withdrawnBy;

  @Column(name = "withdrawn_at")
  private Instant withdrawnAt;

  @Column(name = "withdrawn_reason", columnDefinition = "text")
  private String withdrawnReason;

  @Column(name = "failed_by")
  private UUID failedBy;

  @Column(name = "failed_at")
  private Instant failedAt;

  @Column(name = "failed_code", columnDefinition = "text")
  private String failedCode;

  @Column(name = "failed_note", columnDefinition = "text")
  private String failedNote;

  @Column(name = "failed_approval_id")
  private UUID failedApprovalId;

  protected PharmacyPayment() {}

  /**
   * @param secondPerson somebody else must agree before it is sent. It stays so after a rejection
   */
  public PharmacyPayment(
      UUID pharmacyId,
      BigDecimal total,
      UUID bankChangeId,
      boolean secondPerson,
      UUID preparedBy,
      Instant now) {
    this.id = UUID.randomUUID();
    this.pharmacyId = pharmacyId;
    this.status = PREPARED;
    this.total = total;
    this.bankChangeId = bankChangeId;
    this.secondPerson = secondPerson;
    this.preparedBy = preparedBy;
    this.preparedAt = now;
  }

  public void ask(UUID approvalId) {
    this.approvalId = approvalId;
  }

  public void approve(UUID approvalId, Instant now) {
    this.status = APPROVED;
    this.approvalId = approvalId;
    this.approvedAt = now;
  }

  public void send(UUID by, Instant now) {
    this.status = SENT;
    this.sentBy = by;
    this.sentAt = now;
  }

  /**
   * @param paidOn the day in the statement of the bank
   */
  public void pay(UUID by, String reference, LocalDate paidOn, Instant now) {
    this.status = PAID;
    this.paidBy = by;
    this.reference = reference;
    this.paidOn = paidOn;
    this.paidAt = now;
  }

  public void withdraw(UUID by, String reason, Instant now) {
    this.status = WITHDRAWN;
    this.withdrawnBy = by;
    this.withdrawnReason = reason;
    this.withdrawnAt = now;
  }

  /**
   * @param approvalId needed when {@link #failing} gives a reason
   */
  public void fail(UUID by, String code, String note, UUID approvalId, Instant now) {
    this.status = FAILED;
    this.failedBy = by;
    this.failedCode = code;
    this.failedNote = note;
    this.failedApprovalId = approvalId;
    this.failedAt = now;
  }

  /** Why it can only fail with a second person, see {@link ApprovalRules#failing}. */
  public String failing() {
    return ApprovalRules.failing(PAID.equals(status), approvedAt != null, total);
  }

  /** The money cannot have left yet. */
  public boolean stoppable() {
    return PREPARED.equals(status) || APPROVED.equals(status);
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getStatus() {
    return status;
  }

  public BigDecimal getTotal() {
    return total;
  }

  public boolean isImported() {
    return imported;
  }

  public UUID getBankChangeId() {
    return bankChangeId;
  }

  public UUID getPreparedBy() {
    return preparedBy;
  }

  public Instant getPreparedAt() {
    return preparedAt;
  }

  public boolean isSecondPerson() {
    return secondPerson;
  }

  public UUID getApprovalId() {
    return approvalId;
  }

  public Instant getApprovedAt() {
    return approvedAt;
  }

  public UUID getSentBy() {
    return sentBy;
  }

  public Instant getSentAt() {
    return sentAt;
  }

  public UUID getPaidBy() {
    return paidBy;
  }

  public Instant getPaidAt() {
    return paidAt;
  }

  public LocalDate getPaidOn() {
    return paidOn;
  }

  public String getReference() {
    return reference;
  }

  public UUID getWithdrawnBy() {
    return withdrawnBy;
  }

  public Instant getWithdrawnAt() {
    return withdrawnAt;
  }

  public String getWithdrawnReason() {
    return withdrawnReason;
  }

  public UUID getFailedBy() {
    return failedBy;
  }

  public Instant getFailedAt() {
    return failedAt;
  }

  public String getFailedCode() {
    return failedCode;
  }

  public String getFailedNote() {
    return failedNote;
  }

  public UUID getFailedApprovalId() {
    return failedApprovalId;
  }
}
