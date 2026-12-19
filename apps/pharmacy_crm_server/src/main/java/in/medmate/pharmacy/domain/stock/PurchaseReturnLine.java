package in.medmate.pharmacy.domain.stock;

import in.medmate.pharmacy.domain.stock.StockRules.Asked;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "purchase_return_line")
public class PurchaseReturnLine {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "return_id", nullable = false)
  private UUID returnId;

  @Column(nullable = false)
  private int position;

  @Column(nullable = false)
  private int qty;

  @Column(name = "free_qty", nullable = false)
  private int freeQty;

  @Column(columnDefinition = "text")
  private String reason;

  protected PurchaseReturnLine() {}

  public static PurchaseReturnLine create(UUID pharmacyId, UUID returnId, Asked asked) {
    PurchaseReturnLine row = new PurchaseReturnLine();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.returnId = returnId;
    row.position = asked.position();
    row.qty = asked.qty();
    row.freeQty = asked.freeQty();
    row.reason = asked.reason();
    return row;
  }

  public UUID getReturnId() {
    return returnId;
  }

  public int getPosition() {
    return position;
  }

  public int getQty() {
    return qty;
  }

  public int getFreeQty() {
    return freeQty;
  }

  public String getReason() {
    return reason;
  }
}
