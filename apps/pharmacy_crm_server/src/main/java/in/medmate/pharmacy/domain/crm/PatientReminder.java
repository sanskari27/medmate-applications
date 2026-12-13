package in.medmate.pharmacy.domain.crm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_reminder")
public class PatientReminder {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(nullable = false, columnDefinition = "text")
  private String channel;

  @Column(name = "run_at", nullable = false)
  private Instant runAt;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "sent_at")
  private Instant sentAt;

  protected PatientReminder() {}

  public static PatientReminder create(
      UUID pharmacyId, String phone, String kind, String channel, Instant runAt, String status) {
    PatientReminder row = new PatientReminder();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.phone = phone;
    row.kind = kind;
    row.channel = channel;
    row.runAt = runAt;
    row.status = status;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getPhone() {
    return phone;
  }

  public String getKind() {
    return kind;
  }

  public String getChannel() {
    return channel;
  }

  public Instant getRunAt() {
    return runAt;
  }

  public String getStatus() {
    return status;
  }

  public Instant getSentAt() {
    return sentAt;
  }
}
