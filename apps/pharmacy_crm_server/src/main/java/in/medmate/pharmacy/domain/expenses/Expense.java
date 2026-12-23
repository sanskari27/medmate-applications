package in.medmate.pharmacy.domain.expenses;

import in.medmate.pharmacy.domain.expenses.ExpenseRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "expense")
public class Expense {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false)
  private int seq;

  @Column(nullable = false, columnDefinition = "text")
  private String number;

  @Column(name = "spent_on", nullable = false)
  private LocalDate spentOn;

  @Column(nullable = false, columnDefinition = "text")
  private String party;

  @Column(nullable = false, columnDefinition = "text")
  private String category;

  @Column(name = "payment_mode", nullable = false, columnDefinition = "text")
  private String paymentMode;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(nullable = false)
  private short gst;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "idempotency_key", nullable = false, columnDefinition = "text")
  private String idempotencyKey;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "inserted_at", nullable = false)
  private Instant insertedAt;

  @Column(name = "voided_at")
  private Instant voidedAt;

  @Column(name = "voided_by")
  private UUID voidedBy;

  @Column(name = "void_reason", columnDefinition = "text")
  private String voidReason;

  protected Expense() {}

  public static Expense create(
      UUID pharmacyId,
      int seq,
      Draft draft,
      String idempotencyKey,
      UUID actorAccountId,
      Instant insertedAt) {
    Expense row = new Expense();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.seq = seq;
    row.number = ExpenseRules.number(seq);
    row.spentOn = draft.spentOn();
    row.party = draft.party();
    row.category = draft.category();
    row.paymentMode = draft.paymentMode();
    row.amount = draft.amount();
    row.gst = (short) draft.gst();
    row.note = draft.note();
    row.idempotencyKey = idempotencyKey;
    row.actorAccountId = actorAccountId;
    row.insertedAt = insertedAt;
    return row;
  }

  public void cancel(String reason, UUID actorId, Instant now) {
    this.voidReason = reason;
    this.voidedBy = actorId;
    this.voidedAt = now;
  }

  public String getVoidReason() {
    return voidReason;
  }

  public int getSeq() {
    return seq;
  }

  public String getNumber() {
    return number;
  }

  public LocalDate getSpentOn() {
    return spentOn;
  }

  public String getParty() {
    return party;
  }

  public String getCategory() {
    return category;
  }

  public String getPaymentMode() {
    return paymentMode;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public int getGst() {
    return gst;
  }

  public String getNote() {
    return note;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public Instant getInsertedAt() {
    return insertedAt;
  }
}
