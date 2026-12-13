package in.medmate.pharmacy.domain.prescriptions;

import in.medmate.pharmacy.domain.prescriptions.MedicineRequestRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "medicine_request")
public class MedicineRequest {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false, length = 120)
  private String name;

  @Column(length = 240)
  private String details;

  @Column(nullable = false)
  private int qty;

  @Column(nullable = false, length = 16)
  private String prescription;

  @Column(name = "prescription_upload_id")
  private UUID prescriptionUploadId;

  @Column(nullable = false, length = 16)
  private String timing;

  @Column(name = "needed_at")
  private Instant neededAt;

  @Column(name = "address_id")
  private UUID addressId;

  @Column(name = "address_line", nullable = false, length = 240)
  private String addressLine;

  @Column(nullable = false, length = 13)
  private String phone;

  @Column(length = 500)
  private String note;

  @Column(nullable = false, length = 16)
  private String status;

  @Column(name = "rejection_reason", length = 240)
  private String rejectionReason;

  @Column(name = "product_id", columnDefinition = "text")
  private String productId;

  @Column(name = "product_name", length = 120)
  private String productName;

  @Column(name = "reviewer_account_id")
  private UUID reviewerAccountId;

  @Column(name = "expires_on")
  private LocalDate expiresOn;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  protected MedicineRequest() {}

  public static MedicineRequest pending(
      UUID accountId, Draft draft, String addressLine, Instant createdAt) {
    MedicineRequest row = new MedicineRequest();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.name = draft.name();
    row.details = draft.details();
    row.qty = draft.qty();
    row.prescription = draft.prescription();
    row.prescriptionUploadId = draft.uploadId();
    row.timing = draft.timing();
    row.neededAt = draft.neededAt();
    row.addressId = draft.addressId();
    row.addressLine = addressLine;
    row.phone = draft.phone();
    row.note = draft.note();
    row.status = "pending";
    row.createdAt = createdAt;
    return row;
  }

  public void cancel() {
    this.status = "cancelled";
  }

  public void complete(
      UUID reviewerId, Instant at, String productId, String productName, LocalDate expiresOn) {
    this.status = "completed";
    this.reviewerAccountId = reviewerId;
    this.reviewedAt = at;
    this.productId = productId;
    this.productName = productName;
    this.expiresOn = expiresOn;
  }

  public void reject(UUID reviewerId, Instant at, String reason) {
    this.status = "rejected";
    this.reviewerAccountId = reviewerId;
    this.reviewedAt = at;
    this.rejectionReason = reason;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getName() {
    return name;
  }

  public String getDetails() {
    return details;
  }

  public int getQty() {
    return qty;
  }

  public String getPrescription() {
    return prescription;
  }

  public UUID getPrescriptionUploadId() {
    return prescriptionUploadId;
  }

  public String getTiming() {
    return timing;
  }

  public Instant getNeededAt() {
    return neededAt;
  }

  public UUID getAddressId() {
    return addressId;
  }

  public String getAddressLine() {
    return addressLine;
  }

  public String getPhone() {
    return phone;
  }

  public String getNote() {
    return note;
  }

  public String getStatus() {
    return status;
  }

  public String getRejectionReason() {
    return rejectionReason;
  }

  public String getProductId() {
    return productId;
  }

  public String getProductName() {
    return productName;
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
