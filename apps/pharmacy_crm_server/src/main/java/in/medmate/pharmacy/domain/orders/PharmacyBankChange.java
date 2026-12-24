package in.medmate.pharmacy.domain.orders;

import in.medmate.pharmacy.domain.riders.BankChange;
import in.medmate.pharmacy.domain.riders.RiderBank;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Bank details of a pharmacy with their proof. Finance records them, and a second person confirms
 * them. The last confirmed ones are in use.
 */
@Entity
@Table(name = "pharmacy_bank_change")
public class PharmacyBankChange extends BankChange {

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "proof_key", nullable = false, columnDefinition = "text")
  private String proofKey;

  @Column(name = "proof_type", nullable = false, columnDefinition = "text")
  private String proofType;

  @Column(name = "changed_by", nullable = false)
  private UUID changedBy;

  @Column(name = "approval_id")
  private UUID approvalId;

  protected PharmacyBankChange() {}

  /**
   * @param old the details in use, or null when these are the first ones
   * @param phone of the owner before the change
   */
  public PharmacyBankChange(
      UUID pharmacyId,
      RiderBank fresh,
      RiderBank old,
      String phone,
      String proofKey,
      String proofType,
      UUID changedBy,
      Instant now) {
    super(fresh, old, phone, now);
    this.pharmacyId = pharmacyId;
    this.proofKey = proofKey;
    this.proofType = proofType;
    this.changedBy = changedBy;
  }

  /** Somebody called the shop and asked a second person to confirm. */
  public void ask(UUID approvalId) {
    this.approvalId = approvalId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getProofKey() {
    return proofKey;
  }

  public String getProofType() {
    return proofType;
  }

  public UUID getChangedBy() {
    return changedBy;
  }
}
