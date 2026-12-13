package in.medmate.pharmacy.domain.crm;

import in.medmate.pharmacy.domain.crm.PatientRules.FeedbackNote;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_feedback")
public class PatientFeedback {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(nullable = false)
  private int rating;

  private Integer nps;

  @Column(columnDefinition = "text")
  private String comment;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected PatientFeedback() {}

  public static PatientFeedback create(
      UUID pharmacyId, String phone, FeedbackNote note, Instant recordedAt) {
    PatientFeedback row = new PatientFeedback();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.phone = phone;
    row.rating = note.rating();
    row.nps = note.nps();
    row.comment = note.comment();
    row.recordedAt = recordedAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getPhone() {
    return phone;
  }

  public int getRating() {
    return rating;
  }

  public Integer getNps() {
    return nps;
  }

  public String getComment() {
    return comment;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
