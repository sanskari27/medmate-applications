package in.medmate.pharmacy.domain.stock;

import in.medmate.pharmacy.domain.stock.StockRules.Line;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "inventory_batch")
public class InventoryBatch {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(name = "batch_no", nullable = false, columnDefinition = "text")
  private String batchNo;

  @Column(nullable = false, columnDefinition = "text")
  private String expiry;

  @Column(nullable = false)
  private int qty;

  @Column(name = "paid_qty", nullable = false)
  private int paidQty;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal rate;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal mrp;

  @Column(nullable = false)
  private int gst;

  protected InventoryBatch() {}

  public static InventoryBatch open(UUID pharmacyId, Line line) {
    InventoryBatch row = new InventoryBatch();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.productId = line.productId();
    row.batchNo = line.batchNo();
    row.expiry = line.expiry();
    row.qty = line.qty() + line.freeQty();
    row.paidQty = line.qty();
    row.rate = line.rate();
    row.mrp = line.mrp();
    row.gst = line.gst();
    return row;
  }

  public void add(int qty, int freeQty) {
    this.qty = Math.addExact(this.qty, Math.addExact(qty, freeQty));
    this.paidQty = Math.addExact(this.paidQty, qty);
  }

  public void take(int qty, int freeQty) {
    int freeOnHand = this.qty - this.paidQty;
    if (qty > this.paidQty || freeQty > freeOnHand) {
      throw new IllegalStateException("negative stock");
    }
    this.qty -= qty + freeQty;
    this.paidQty -= qty;
  }

  public int[] sell(int units) {
    if (units < 1 || units > this.qty) {
      throw new IllegalStateException("negative stock");
    }
    int paidTake = Math.min(this.paidQty, units);
    int freeTake = units - paidTake;
    this.qty -= units;
    this.paidQty -= paidTake;
    return new int[] {paidTake, freeTake};
  }

  // shortcut: free is the tail of the sale, so the caller restores free first, upgrade if a sale
  // can interleave them
  public void restore(int paid, int free) {
    if (paid < 0 || free < 0 || Math.addExact(paid, free) < 1) {
      throw new IllegalStateException("negative stock");
    }
    this.qty = Math.addExact(this.qty, Math.addExact(paid, free));
    this.paidQty = Math.addExact(this.paidQty, paid);
  }

  public String getProductId() {
    return productId;
  }

  public String getBatchNo() {
    return batchNo;
  }

  public String getExpiry() {
    return expiry;
  }

  public int getQty() {
    return qty;
  }

  public int getPaidQty() {
    return paidQty;
  }

  public BigDecimal getRate() {
    return rate;
  }

  public BigDecimal getMrp() {
    return mrp;
  }

  public int getGst() {
    return gst;
  }
}
