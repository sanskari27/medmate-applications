package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "customer_order_line")
public class CustomerOrderLine {

  @Id private UUID id;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(columnDefinition = "text")
  private String image;

  @Column(nullable = false)
  private int qty;

  @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
  private BigDecimal unitPrice;

  @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
  private BigDecimal lineTotal;

  @Column(name = "requires_prescription", nullable = false)
  private boolean requiresPrescription;

  protected CustomerOrderLine() {}

  public static CustomerOrderLine open(
      UUID orderId,
      UUID pharmacyId,
      String productId,
      String name,
      String image,
      int qty,
      BigDecimal unitPrice,
      BigDecimal lineTotal,
      boolean requiresPrescription) {
    CustomerOrderLine row = new CustomerOrderLine();
    row.id = UUID.randomUUID();
    row.orderId = orderId;
    row.pharmacyId = pharmacyId;
    row.productId = productId;
    row.name = name;
    row.image = image;
    row.qty = qty;
    row.unitPrice = unitPrice;
    row.lineTotal = lineTotal;
    row.requiresPrescription = requiresPrescription;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public void setOrderId(UUID orderId) {
    this.orderId = orderId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getProductId() {
    return productId;
  }

  public String getName() {
    return name;
  }

  public String getImage() {
    return image;
  }

  public int getQty() {
    return qty;
  }

  public BigDecimal getUnitPrice() {
    return unitPrice;
  }

  public BigDecimal getLineTotal() {
    return lineTotal;
  }

  public boolean isRequiresPrescription() {
    return requiresPrescription;
  }
}
