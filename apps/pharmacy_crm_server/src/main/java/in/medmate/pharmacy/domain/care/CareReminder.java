package in.medmate.pharmacy.domain.care;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "care_reminder")
public class CareReminder {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "dose_id", nullable = false)
  private UUID doseId;

  @Column(name = "run_at", nullable = false)
  private Instant runAt;

  @Column(name = "sent_at")
  private Instant sentAt;

  protected CareReminder() {}

  public static CareReminder queue(UUID accountId, UUID doseId, Instant runAt) {
    CareReminder row = new CareReminder();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.doseId = doseId;
    row.runAt = runAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getDoseId() {
    return doseId;
  }

  public Instant getRunAt() {
    return runAt;
  }

  public Instant getSentAt() {
    return sentAt;
  }

  public void markSent(Instant sentAt) {
    this.sentAt = sentAt;
  }
}
