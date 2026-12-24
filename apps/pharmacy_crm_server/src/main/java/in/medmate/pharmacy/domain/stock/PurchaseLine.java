package in.medmate.pharmacy.domain.stock;

import in.medmate.pharmacy.domain.stock.StockRules.Line;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "purchase_line")
public class PurchaseLine {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "purchase_id", nullable = false)
  private UUID purchaseId;

  @Column(nullable = false)
  private int position;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(name = "batch_no", nullable = false, columnDefinition = "text")
  private String batchNo;

  @Column(nullable = false, columnDefinition = "text")
  private String expiry;

  @Column(nullable = false)
  private int qty;

  @Column(name = "free_qty", nullable = false)
  private int freeQty;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal rate;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal mrp;

  @Column(nullable = false, precision = 5, scale = 2)
  private BigDecimal discount;

  @Column(nullable = false)
  private int gst;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(name = "sell_loose", nullable = false)
  private boolean sellLoose;

  @Column(name = "units_per_pack")
  private Integer unitsPerPack;

  protected PurchaseLine() {}

  public static PurchaseLine create(UUID pharmacyId, UUID purchaseId, int position, Line line) {
    PurchaseLine row = new PurchaseLine();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.purchaseId = purchaseId;
    row.position = position;
    row.productId = line.productId();
    row.batchNo = line.batchNo();
    row.expiry = line.expiry();
    row.qty = line.qty();
    row.freeQty = line.freeQty();
    row.rate = line.rate();
    row.mrp = line.mrp();
    row.discount = line.discount();
    row.gst = line.gst();
    row.amount = line.amount();
    row.sellLoose = line.sellLoose();
    row.unitsPerPack = line.unitsPerPack();
    return row;
  }

  public UUID getPurchaseId() {
    return purchaseId;
  }

  public int getPosition() {
    return position;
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

  public int getFreeQty() {
    return freeQty;
  }

  public BigDecimal getRate() {
    return rate;
  }

  public BigDecimal getMrp() {
    return mrp;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public int getGst() {
    return gst;
  }

  public BigDecimal getAmount() {
    return amount;
  }
}
