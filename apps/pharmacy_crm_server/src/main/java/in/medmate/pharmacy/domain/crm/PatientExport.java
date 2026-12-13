package in.medmate.pharmacy.domain.crm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_export")
public class PatientExport {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "exported_at", nullable = false)
  private Instant exportedAt;

  protected PatientExport() {}

  public static PatientExport create(UUID pharmacyId, UUID actorAccountId, Instant exportedAt) {
    PatientExport row = new PatientExport();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.actorAccountId = actorAccountId;
    row.exportedAt = exportedAt;
    return row;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public Instant getExportedAt() {
    return exportedAt;
  }
}
