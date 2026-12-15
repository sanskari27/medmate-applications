package in.medmate.pharmacy.domain.hospital;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "hospital_repayment_counter")
public class HospitalRepaymentCounter {

  @Id
  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(name = "last_number", nullable = false)
  private int lastNumber;

  protected HospitalRepaymentCounter() {}

  public static HospitalRepaymentCounter open(UUID pharmacyId) {
    HospitalRepaymentCounter row = new HospitalRepaymentCounter();
    row.pharmacyId = pharmacyId;
    row.lastNumber = 0;
    return row;
  }

  public int issue() {
    lastNumber++;
    return lastNumber;
  }
}
