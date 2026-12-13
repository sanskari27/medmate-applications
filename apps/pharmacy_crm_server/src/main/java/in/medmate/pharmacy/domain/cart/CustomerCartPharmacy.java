package in.medmate.pharmacy.domain.cart;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "customer_cart_pharmacy")
public class CustomerCartPharmacy {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  protected CustomerCartPharmacy() {}

  public static CustomerCartPharmacy create(UUID accountId, UUID pharmacyId) {
    CustomerCartPharmacy row = new CustomerCartPharmacy();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.pharmacyId = pharmacyId;
    return row;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }
}
