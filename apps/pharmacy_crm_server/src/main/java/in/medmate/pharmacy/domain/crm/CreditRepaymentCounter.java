package in.medmate.pharmacy.domain.crm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "credit_repayment_counter")
public class CreditRepaymentCounter {

  @Id
  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(name = "last_number", nullable = false)
  private int lastNumber;

  protected CreditRepaymentCounter() {}

  public static CreditRepaymentCounter open(UUID pharmacyId) {
    CreditRepaymentCounter row = new CreditRepaymentCounter();
    row.pharmacyId = pharmacyId;
    row.lastNumber = 0;
    return row;
  }

  public int issue() {
    lastNumber++;
    return lastNumber;
  }
}
