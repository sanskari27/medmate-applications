package in.medmate.pharmacy.domain.care;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "customer_medicine_time")
public class CustomerMedicineTime {

  @Id private UUID id;

  @Column(name = "medicine_id", nullable = false)
  private UUID medicineId;

  @Column(name = "local_time", nullable = false)
  private LocalTime localTime;

  protected CustomerMedicineTime() {}

  public static CustomerMedicineTime create(UUID medicineId, LocalTime localTime) {
    CustomerMedicineTime row = new CustomerMedicineTime();
    row.id = UUID.randomUUID();
    row.medicineId = medicineId;
    row.localTime = localTime;
    return row;
  }

  public UUID getMedicineId() {
    return medicineId;
  }

  public LocalTime getLocalTime() {
    return localTime;
  }
}
