package in.medmate.pharmacy.domain.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sale_return")
public class SaleReturn {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "bill_id", nullable = false)
  private UUID billId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal refunded;

  @Column(name = "idempotency_key", columnDefinition = "text")
  private String idempotencyKey;

  protected SaleReturn() {}

  /** The part that was given back as money. The rest only lowers what the patient owes. */
  public void refunded(BigDecimal refunded) {
    this.refunded = refunded;
  }

  public BigDecimal getRefunded() {
    return refunded;
  }

  public void keyed(String key) {
    this.idempotencyKey = key;
  }

  public static SaleReturn create(
      UUID pharmacyId,
      UUID billId,
      String code,
      BigDecimal amount,
      UUID actorAccountId,
      Instant recordedAt) {
    SaleReturn row = new SaleReturn();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.billId = billId;
    row.code = code;
    row.amount = amount;
    row.refunded = amount;
    row.actorAccountId = actorAccountId;
    row.recordedAt = recordedAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getBillId() {
    return billId;
  }

  public String getCode() {
    return code;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
