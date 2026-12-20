package in.medmate.pharmacy.domain.notifications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pharmacy_notification")
public class PharmacyNotification {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false)
  private String type;

  @Column(nullable = false)
  private String title;

  @Column(nullable = false)
  private String body;

  @Column(name = "subject_id")
  private String subjectId;

  @Column(nullable = false)
  private String href;

  @Column(name = "dedupe_key", nullable = false)
  private String dedupeKey;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "cleared_at")
  private Instant clearedAt;

  protected PharmacyNotification() {}

  public static PharmacyNotification open(
      UUID pharmacyId,
      String type,
      String title,
      String body,
      String subjectId,
      String href,
      String dedupeKey,
      Instant createdAt) {
    PharmacyNotification row = new PharmacyNotification();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.type = type;
    row.title = title;
    row.body = body;
    row.subjectId = subjectId;
    row.href = href;
    row.dedupeKey = dedupeKey;
    row.createdAt = createdAt;
    return row;
  }

  public void clear(Instant at) {
    this.clearedAt = at;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getType() {
    return type;
  }

  public String getTitle() {
    return title;
  }

  public String getBody() {
    return body;
  }

  public String getSubjectId() {
    return subjectId;
  }

  public String getHref() {
    return href;
  }

  public String getDedupeKey() {
    return dedupeKey;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getClearedAt() {
    return clearedAt;
  }
}
