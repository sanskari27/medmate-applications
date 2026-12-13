package in.medmate.pharmacy.domain.offers;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "offer_code")
public class OfferCode {

  @Id
  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(name = "last_number", nullable = false)
  private int lastNumber;

  protected OfferCode() {}

  public static OfferCode first(UUID pharmacyId) {
    OfferCode row = new OfferCode();
    row.pharmacyId = pharmacyId;
    row.lastNumber = 1;
    return row;
  }

  public int number() {
    return lastNumber;
  }

  public int allocateNext() {
    lastNumber = lastNumber + 1;
    return lastNumber;
  }
}
