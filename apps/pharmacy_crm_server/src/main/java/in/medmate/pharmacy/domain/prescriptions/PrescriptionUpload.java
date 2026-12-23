package in.medmate.pharmacy.domain.prescriptions;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "prescription_upload")
public class PrescriptionUpload {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "file_name", nullable = false, length = 120)
  private String fileName;

  @Column(name = "content_type", nullable = false, length = 32)
  private String contentType;

  @Column(name = "object_key", nullable = false, unique = true, columnDefinition = "text")
  private String objectKey;

  @Column(nullable = false, length = 16)
  private String status;

  @Column(name = "rejection_reason", length = 240)
  private String rejectionReason;

  @Column(name = "reviewer_account_id")
  private UUID reviewerAccountId;

  @Column(name = "prescribed_by", columnDefinition = "text")
  private String prescribedBy;

  @Column(name = "expires_on")
  private LocalDate expiresOn;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  protected PrescriptionUpload() {}

  public static PrescriptionUpload pending(
      UUID id,
      UUID accountId,
      String fileName,
      String contentType,
      String objectKey,
      Instant createdAt) {
    PrescriptionUpload row = new PrescriptionUpload();
    row.id = id;
    row.accountId = accountId;
    row.fileName = fileName;
    row.contentType = contentType;
    row.objectKey = objectKey;
    row.status = "pending";
    row.createdAt = createdAt;
    return row;
  }

  public void approve(UUID reviewerId, Instant at, LocalDate expiresOn) {
    this.status = "approved";
    this.reviewerAccountId = reviewerId;
    this.reviewedAt = at;
    this.expiresOn = expiresOn;
  }

  public void reject(UUID reviewerId, Instant at, String reason) {
    this.status = "rejected";
    this.reviewerAccountId = reviewerId;
    this.reviewedAt = at;
    this.rejectionReason = reason;
  }

  public void prescriber(String name) {
    this.prescribedBy = name;
  }

  /** The number that links a bill to this prescription. */
  public String number() {
    return "RX-" + id.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
  }

  public String getPrescribedBy() {
    return prescribedBy;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getFileName() {
    return fileName;
  }

  public String getContentType() {
    return contentType;
  }

  public String getObjectKey() {
    return objectKey;
  }

  public String getStatus() {
    return status;
  }

  public String getRejectionReason() {
    return rejectionReason;
  }

  public UUID getReviewerAccountId() {
    return reviewerAccountId;
  }

  public LocalDate getExpiresOn() {
    return expiresOn;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getReviewedAt() {
    return reviewedAt;
  }
}
