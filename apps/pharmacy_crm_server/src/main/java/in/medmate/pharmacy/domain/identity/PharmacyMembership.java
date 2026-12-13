package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "pharmacy_membership")
public class PharmacyMembership {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  protected PharmacyMembership() {}

  public PharmacyMembership(UUID accountId, UUID pharmacyId) {
    this.accountId = accountId;
    this.pharmacyId = pharmacyId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }
}
