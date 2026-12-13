package in.medmate.pharmacy.domain.care;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "customer_prescription_line")
public class CustomerPrescriptionLine {

  @Id private UUID id;

  @Column(name = "prescription_id", nullable = false)
  private UUID prescriptionId;

  @Column(name = "product_id", columnDefinition = "text")
  private String productId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(name = "dose_label", nullable = false, columnDefinition = "text")
  private String doseLabel;

  @Column(nullable = false)
  private boolean scheduled;

  protected CustomerPrescriptionLine() {}

  public static CustomerPrescriptionLine create(
      UUID prescriptionId, String productId, String name, String doseLabel) {
    CustomerPrescriptionLine row = new CustomerPrescriptionLine();
    row.id = UUID.randomUUID();
    row.prescriptionId = prescriptionId;
    row.productId = productId;
    row.name = name;
    row.doseLabel = doseLabel;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPrescriptionId() {
    return prescriptionId;
  }

  public String getProductId() {
    return productId;
  }

  public String getName() {
    return name;
  }

  public String getDoseLabel() {
    return doseLabel;
  }

  public boolean isScheduled() {
    return scheduled;
  }

  public void markScheduled() {
    scheduled = true;
  }
}
