package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pharmacy_block_request")
public class PharmacyBlockRequest {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(length = 2000)
  private String reason;

  /** Null in a request from before the reason codes. */
  @Column(name = "reason_code", length = 40)
  private String reasonCode;

  @Column(nullable = false, length = 16)
  private String status;

  @Column(name = "requested_by", nullable = false)
  private UUID requestedBy;

  @Column(name = "requested_at", nullable = false)
  private Instant requestedAt;

  @Column(name = "decided_by")
  private UUID decidedBy;

  @Column(name = "decided_at")
  private Instant decidedAt;

  protected PharmacyBlockRequest() {}

  public PharmacyBlockRequest(
      UUID id,
      UUID pharmacyId,
      String reasonCode,
      String reason,
      UUID requestedBy,
      Instant requestedAt) {
    this.id = id;
    this.pharmacyId = pharmacyId;
    this.reasonCode = reasonCode;
    this.reason = reason;
    this.status = "open";
    this.requestedBy = requestedBy;
    this.requestedAt = requestedAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getReason() {
    return reason;
  }

  public String getStatus() {
    return status;
  }

  public UUID getRequestedBy() {
    return requestedBy;
  }

  public Instant getRequestedAt() {
    return requestedAt;
  }

  public UUID getDecidedBy() {
    return decidedBy;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public void decide(String status, UUID decidedBy, Instant decidedAt) {
    this.status = status;
    this.decidedBy = decidedBy;
    this.decidedAt = decidedAt;
  }
}
