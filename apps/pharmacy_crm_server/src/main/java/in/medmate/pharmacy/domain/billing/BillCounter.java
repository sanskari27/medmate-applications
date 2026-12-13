package in.medmate.pharmacy.domain.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "bill_counter")
public class BillCounter {

  @Id
  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(name = "last_number", nullable = false)
  private int lastNumber;

  protected BillCounter() {}

  public static BillCounter open(UUID pharmacyId) {
    BillCounter row = new BillCounter();
    row.pharmacyId = pharmacyId;
    row.lastNumber = 0;
    return row;
  }

  public int issue() {
    lastNumber++;
    return lastNumber;
  }
}
