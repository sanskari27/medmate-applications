package in.medmate.pharmacy.domain.riders;

import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.shared.security.SecretText;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "rider_cashout")
public class RiderCashout {

  public static final String REQUESTED = "requested";

  /** Somebody is making the transfer, or has made it. */
  public static final String SENT = "sent";

  public static final String PAID = "paid";
  public static final String REJECTED = "rejected";

  /** The transfer was not made or came back. With {@code decidedAt} it was marked as paid. */
  public static final String FAILED = "failed";

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false)
  private int amount;

  @Column(nullable = false)
  private String status;

  @Column(name = "payout_kind", nullable = false)
  private String payoutKind;

  @Column(name = "account_holder")
  private String accountHolder;

  // Encryption gives a new text each time, and the database refuses a new text here.
  @Column(name = "account_number", updatable = false)
  @Convert(converter = SecretText.class)
  private String accountNumber;

  private String ifsc;

  @Column(name = "upi_id")
  private String upiId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "decided_at")
  private Instant decidedAt;

  @Column(name = "decided_by")
  private UUID decidedBy;

  @Column(name = "approval_id")
  private UUID approvalId;

  @Column(name = "approved_at")
  private Instant approvedAt;

  @Column(name = "bank_change_id")
  private UUID bankChangeId;

  @Column(name = "sent_at")
  private Instant sentAt;

  @Column(name = "sent_by")
  private UUID sentBy;

  @Column(columnDefinition = "text")
  private String reference;

  @Column(name = "paid_on")
  private LocalDate paidOn;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "failed_at")
  private Instant failedAt;

  @Column(name = "failed_by")
  private UUID failedBy;

  @Column(name = "failed_approval_id")
  private UUID failedApprovalId;

  protected RiderCashout() {}

  /**
   * @param bankChangeId the change of these details that nobody has confirmed yet, or null
   */
  public static RiderCashout request(
      UUID accountId, int amount, RiderBank bank, UUID bankChangeId, Instant createdAt) {
    RiderCashout row = new RiderCashout();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.amount = amount;
    row.status = REQUESTED;
    row.payoutKind = bank.kind();
    row.accountHolder = bank.holder();
    row.accountNumber = bank.accountNumber();
    row.ifsc = bank.ifsc();
    row.upiId = bank.upiId();
    row.bankChangeId = bankChangeId;
    row.createdAt = createdAt;
    return row;
  }

  /** Somebody asked for a second person. */
  public void ask(UUID approvalId) {
    this.approvalId = approvalId;
  }

  /** The second person agreed, so finance can pay it. */
  public void approve(UUID approvalId, Instant now) {
    this.approvalId = approvalId;
    this.approvedAt = now;
  }

  /** The account number or the UPI id. */
  public String number() {
    return RiderBank.BANK.equals(payoutKind) ? accountNumber : upiId;
  }

  /** Before the transfer is made, so that nobody else makes it too. */
  public void send(UUID by, Instant now) {
    status = SENT;
    sentBy = by;
    sentAt = now;
  }

  public void pay(UUID by, String reference, LocalDate paidOn, Instant now) {
    status = PAID;
    this.reference = reference;
    this.paidOn = paidOn;
    decidedBy = by;
    decidedAt = now;
  }

  public void reject(UUID by, String code, String note, Instant now) {
    status = REJECTED;
    reasonCode = code;
    this.note = note;
    decidedBy = by;
    decidedAt = now;
  }

  /**
   * @param approvalId needed when {@link #failing} gives a reason
   */
  public void fail(UUID by, String code, String note, UUID approvalId, Instant now) {
    status = FAILED;
    reasonCode = code;
    this.note = note;
    failedBy = by;
    failedAt = now;
    failedApprovalId = approvalId;
  }

  /** Why it can only fail with a second person, see {@link ApprovalRules#failing}. */
  public String failing() {
    return ApprovalRules.failing(wasPaid(), approvedAt != null, BigDecimal.valueOf(amount));
  }

  /** It was marked as paid, also when the money came back later. */
  public boolean wasPaid() {
    return PAID.equals(status) || FAILED.equals(status) && decidedAt != null;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public int getAmount() {
    return amount;
  }

  public String getStatus() {
    return status;
  }

  public String getPayoutKind() {
    return payoutKind;
  }

  public String getAccountHolder() {
    return accountHolder;
  }

  public String getAccountNumber() {
    return accountNumber;
  }

  public String getIfsc() {
    return ifsc;
  }

  public String getUpiId() {
    return upiId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public UUID getApprovalId() {
    return approvalId;
  }

  public Instant getApprovedAt() {
    return approvedAt;
  }

  public UUID getBankChangeId() {
    return bankChangeId;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public UUID getDecidedBy() {
    return decidedBy;
  }

  public Instant getSentAt() {
    return sentAt;
  }

  public UUID getSentBy() {
    return sentBy;
  }

  public String getReference() {
    return reference;
  }

  public LocalDate getPaidOn() {
    return paidOn;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getNote() {
    return note;
  }

  public Instant getFailedAt() {
    return failedAt;
  }

  public UUID getFailedBy() {
    return failedBy;
  }

  public UUID getFailedApprovalId() {
    return failedApprovalId;
  }
}
