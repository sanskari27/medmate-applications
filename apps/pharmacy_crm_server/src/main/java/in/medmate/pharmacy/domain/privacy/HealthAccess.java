package in.medmate.pharmacy.domain.privacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One look at a person's health record by somebody else. Rows are never changed. */
@Entity
@Table(name = "health_access_log")
public class HealthAccess {

  public static final String PRESCRIPTION = "prescription";
  public static final String PATIENT = "patient";

  @Id private UUID id;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "subject_account_id")
  private UUID subjectAccountId;

  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(name = "record_id", nullable = false, columnDefinition = "text")
  private String recordId;

  @Column(name = "viewed_at", nullable = false)
  private Instant viewedAt;

  protected HealthAccess() {}

  public static HealthAccess of(
      UUID actorAccountId,
      UUID subjectAccountId,
      UUID pharmacyId,
      String kind,
      String recordId,
      Instant viewedAt) {
    HealthAccess row = new HealthAccess();
    row.id = UUID.randomUUID();
    row.actorAccountId = actorAccountId;
    row.subjectAccountId = subjectAccountId;
    row.pharmacyId = pharmacyId;
    row.kind = kind;
    row.recordId = recordId;
    row.viewedAt = viewedAt;
    return row;
  }
}
