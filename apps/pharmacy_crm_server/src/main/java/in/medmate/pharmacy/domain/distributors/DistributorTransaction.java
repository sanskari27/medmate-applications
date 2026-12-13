package in.medmate.pharmacy.domain.distributors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "distributor_transaction")
public class DistributorTransaction {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "distributor_id", nullable = false)
  private UUID distributorId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(name = "code_number", nullable = false)
  private int codeNumber;

  @Column(nullable = false, columnDefinition = "text")
  private String type;

  @Column(name = "amount_rupees", nullable = false)
  private int amountRupees;

  @Column(columnDefinition = "text")
  private String reference;

  @Column(columnDefinition = "text")
  private String note;

  @Column(columnDefinition = "text")
  private String mode;

  @Column(name = "idempotency_key", columnDefinition = "text")
  private String idempotencyKey;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected DistributorTransaction() {}

  public static DistributorTransaction create(
      UUID pharmacyId,
      UUID distributorId,
      int codeNumber,
      String type,
      int amountRupees,
      String reference,
      String note,
      String mode,
      String idempotencyKey,
      UUID actorAccountId,
      Instant recordedAt) {
    DistributorTransaction row = new DistributorTransaction();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.distributorId = distributorId;
    row.codeNumber = codeNumber;
    row.code = DistributorRules.code("TXN", codeNumber);
    row.type = type;
    row.amountRupees = amountRupees;
    row.reference = reference;
    row.note = note;
    row.mode = mode;
    row.idempotencyKey = idempotencyKey;
    row.actorAccountId = actorAccountId;
    row.recordedAt = recordedAt;
    return row;
  }

  public UUID getDistributorId() {
    return distributorId;
  }

  public String getCode() {
    return code;
  }

  public String getType() {
    return type;
  }

  public int getAmountRupees() {
    return amountRupees;
  }

  public String getReference() {
    return reference;
  }

  public String getNote() {
    return note;
  }

  public String getMode() {
    return mode;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
