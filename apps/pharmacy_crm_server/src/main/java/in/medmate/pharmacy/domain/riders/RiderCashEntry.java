package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One change of the cash that a rider holds ({@code amount}) or of what the rider owes after a
 * shortage ({@code owed}). The database refuses every change of a row. A mistake gets a correction.
 */
@Entity
@Table(name = "rider_cash_entry")
public class RiderCashEntry {

  public static final String COLLECTED = "collected";
  public static final String DEPOSITED = "deposited";
  public static final String SHORTAGE = "shortage";
  public static final String REPAID = "repaid";
  public static final String CORRECTION = "correction";

  /**
   * How money reached MedMate.
   *
   * @param method {@code cash}, {@code bank} or {@code upi}
   * @param reference of the bank, null for cash
   * @param referenceKey what the reference is compared by, null for cash
   * @param photoKey in the private storage, or null
   */
  public record HandIn(
      String method, String reference, String referenceKey, String photoKey, String photoType) {}

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "recorded_by", nullable = false)
  private UUID recordedBy;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  @Column(name = "idempotency_key")
  private String idempotencyKey;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal owed;

  private String method;

  @Column(columnDefinition = "text")
  private String reference;

  @Column(name = "reference_key", columnDefinition = "text")
  private String referenceKey;

  @Column(name = "photo_key", columnDefinition = "text")
  private String photoKey;

  @Column(name = "photo_type", columnDefinition = "text")
  private String photoType;

  @Column(name = "corrects_id")
  private UUID correctsId;

  @Column(name = "reason_code", columnDefinition = "text")
  private String reasonCode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "approval_id")
  private UUID approvalId;

  protected RiderCashEntry() {}

  public static RiderCashEntry collected(
      UUID accountId, UUID orderId, BigDecimal amount, Instant now) {
    RiderCashEntry row = row(accountId, COLLECTED, amount, BigDecimal.ZERO, accountId, now);
    row.orderId = orderId;
    return row;
  }

  public static RiderCashEntry deposited(
      UUID accountId, BigDecimal amount, HandIn how, String key, UUID by, Instant now) {
    return row(accountId, DEPOSITED, amount.negate(), BigDecimal.ZERO, by, now).paid(how, key);
  }

  public static RiderCashEntry repaid(
      UUID accountId, BigDecimal amount, HandIn how, String key, UUID by, Instant now) {
    return row(accountId, REPAID, BigDecimal.ZERO, amount.negate(), by, now).paid(how, key);
  }

  /** The cash is not coming. From now on the rider owes the amount and does not hold it. */
  public static RiderCashEntry shortage(
      UUID accountId, BigDecimal amount, String reason, UUID approvalId, UUID by, Instant now) {
    RiderCashEntry row = row(accountId, SHORTAGE, amount.negate(), amount, by, now);
    row.note = reason;
    row.approvalId = approvalId;
    return row;
  }

  /**
   * Takes back this much of a wrong entry, in the opposite direction on both sums.
   *
   * @param amount above zero
   * @param approvalId null when one person did it alone
   */
  public static RiderCashEntry correction(
      RiderCashEntry wrong,
      BigDecimal amount,
      String code,
      String note,
      String key,
      UUID approvalId,
      UUID by,
      Instant now) {
    RiderCashEntry row =
        row(wrong.accountId, CORRECTION, wrong.heldBack(amount), wrong.owedBack(amount), by, now);
    row.correctsId = wrong.id;
    // The same transfer. When all of it is taken back, its reference is free again.
    row.reference = wrong.reference;
    row.referenceKey = wrong.referenceKey;
    row.reasonCode = code;
    row.note = note;
    row.idempotencyKey = key;
    row.approvalId = approvalId;
    return row;
  }

  /** What a correction of this entry adds to the cash held. */
  public BigDecimal heldBack(BigDecimal taken) {
    return taken.multiply(BigDecimal.valueOf(-amount.signum()));
  }

  /** What a correction of this entry adds to the money owed. */
  public BigDecimal owedBack(BigDecimal taken) {
    return taken.multiply(BigDecimal.valueOf(-owed.signum()));
  }

  /** The money in this entry, without a sign. */
  public BigDecimal size() {
    return amount.abs().max(owed.abs());
  }

  private RiderCashEntry paid(HandIn how, String key) {
    method = how.method();
    reference = how.reference();
    referenceKey = how.referenceKey();
    photoKey = how.photoKey();
    photoType = how.photoType();
    idempotencyKey = key;
    return this;
  }

  private static RiderCashEntry row(
      UUID accountId, String kind, BigDecimal amount, BigDecimal owed, UUID by, Instant now) {
    RiderCashEntry row = new RiderCashEntry();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.kind = kind;
    row.amount = amount;
    row.owed = owed;
    row.recordedBy = by;
    row.recordedAt = now;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getKind() {
    return kind;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public BigDecimal getOwed() {
    return owed;
  }

  public String getMethod() {
    return method;
  }

  public String getReference() {
    return reference;
  }

  public String getReferenceKey() {
    return referenceKey;
  }

  public String getPhotoKey() {
    return photoKey;
  }

  public String getPhotoType() {
    return photoType;
  }

  public UUID getCorrectsId() {
    return correctsId;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getNote() {
    return note;
  }
}
