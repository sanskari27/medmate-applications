package in.medmate.pharmacy.domain.crm;

import in.medmate.pharmacy.domain.crm.PatientRules.Repayment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credit_repayment")
public class CreditRepayment {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(nullable = false, columnDefinition = "text")
  private String mode;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "idempotency_key", nullable = false, columnDefinition = "text")
  private String idempotencyKey;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  protected CreditRepayment() {}

  public static CreditRepayment create(
      UUID pharmacyId,
      String phone,
      String code,
      Repayment repayment,
      String idempotencyKey,
      UUID actorAccountId,
      Instant recordedAt) {
    CreditRepayment row = new CreditRepayment();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.phone = phone;
    row.code = code;
    row.amount = repayment.amount();
    row.mode = repayment.mode();
    row.note = repayment.note();
    row.idempotencyKey = idempotencyKey;
    row.actorAccountId = actorAccountId;
    row.recordedAt = recordedAt;
    return row;
  }

  public String getPhone() {
    return phone;
  }

  public String getCode() {
    return code;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getMode() {
    return mode;
  }

  public String getNote() {
    return note;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
