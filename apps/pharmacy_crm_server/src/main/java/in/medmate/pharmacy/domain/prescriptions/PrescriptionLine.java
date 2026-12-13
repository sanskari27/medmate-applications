package in.medmate.pharmacy.domain.prescriptions;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "prescription_upload_line")
public class PrescriptionLine {

  @Id private UUID id;

  @Column(name = "upload_id", nullable = false)
  private UUID uploadId;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(nullable = false)
  private int qty;

  protected PrescriptionLine() {}

  public static PrescriptionLine create(UUID uploadId, String productId, String name, int qty) {
    PrescriptionLine row = new PrescriptionLine();
    row.id = UUID.randomUUID();
    row.uploadId = uploadId;
    row.productId = productId;
    row.name = name;
    row.qty = qty;
    return row;
  }

  public String getProductId() {
    return productId;
  }

  public String getName() {
    return name;
  }

  public int getQty() {
    return qty;
  }
}
