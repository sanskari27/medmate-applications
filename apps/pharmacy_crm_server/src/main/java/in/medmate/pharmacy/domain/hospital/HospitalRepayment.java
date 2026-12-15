package in.medmate.pharmacy.domain.hospital;

import in.medmate.pharmacy.domain.hospital.HospitalRules.Repayment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hospital_repayment")
public class HospitalRepayment {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "hospital_id", nullable = false)
  private UUID hospitalId;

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

  protected HospitalRepayment() {}

  public static HospitalRepayment create(
      UUID pharmacyId,
      UUID hospitalId,
      String code,
      Repayment repayment,
      String idempotencyKey,
      UUID actorAccountId,
      Instant recordedAt) {
    HospitalRepayment row = new HospitalRepayment();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.hospitalId = hospitalId;
    row.code = code;
    row.amount = repayment.amount();
    row.mode = repayment.mode();
    row.note = repayment.note();
    row.idempotencyKey = idempotencyKey;
    row.actorAccountId = actorAccountId;
    row.recordedAt = recordedAt;
    return row;
  }

  public UUID getHospitalId() {
    return hospitalId;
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
