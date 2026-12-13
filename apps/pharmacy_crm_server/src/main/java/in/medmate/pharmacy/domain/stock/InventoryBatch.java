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

  @Column(name = "sell_loose", nullable = false)
  private boolean sellLoose;

  @Column(name = "units_per_pack")
  private Integer unitsPerPack;

  @Column(name = "loose_qty", nullable = false)
  private int looseQty;

  @Column(name = "loose_paid", nullable = false)
  private boolean loosePaid;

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
    row.sellLoose = line.sellLoose();
    row.unitsPerPack = line.unitsPerPack();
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

  public int[] sellParts(int strips, int tablets) {
    if (strips < 0 || tablets < 0 || strips + tablets < 1) {
      throw new IllegalStateException("negative stock");
    }
    if (tablets > 0
        && (!this.sellLoose || this.unitsPerPack == null || tablets >= this.unitsPerPack)) {
      throw new IllegalStateException("negative stock");
    }
    boolean open = tablets > this.looseQty;
    if (strips > this.qty || (open && this.qty - strips < 1)) {
      throw new IllegalStateException("negative stock");
    }
    int[] stripsTaken = strips == 0 ? new int[] {0, 0} : sell(strips);
    if (tablets == 0) {
      return new int[] {stripsTaken[0], stripsTaken[1], 0, 0};
    }
    int paidTablets = 0;
    int freeTablets = 0;
    int fromOpen = Math.min(this.looseQty, tablets);
    if (fromOpen > 0) {
      if (this.loosePaid) {
        paidTablets += fromOpen;
      } else {
        freeTablets += fromOpen;
      }
      this.looseQty -= fromOpen;
      if (this.looseQty == 0) {
        this.loosePaid = false;
      }
    }
    int still = tablets - fromOpen;
    if (still > 0) {
      int[] opened = sell(1);
      if (opened[0] == 1) {
        paidTablets += still;
      } else {
        freeTablets += still;
      }
      this.looseQty = this.unitsPerPack - still;
      this.loosePaid = opened[0] == 1;
    }
    return new int[] {stripsTaken[0], stripsTaken[1], paidTablets, freeTablets};
  }

  public void restoreLoose(int paidTablets, int freeTablets) {
    if (paidTablets < 0 || freeTablets < 0) {
      throw new IllegalStateException("negative stock");
    }
    if (paidTablets == 0 && freeTablets == 0) {
      return;
    }
    if (!this.sellLoose || this.unitsPerPack == null) {
      throw new IllegalStateException("negative stock");
    }
    if (paidTablets > 0) {
      putBack(paidTablets, true);
    }
    if (freeTablets > 0) {
      putBack(freeTablets, false);
    }
  }

  private void putBack(int tablets, boolean paid) {
    if (this.looseQty > 0 && this.loosePaid != paid) {
      throw new IllegalStateException("open strip");
    }
    int total = this.looseQty + tablets;
    int packs = total / this.unitsPerPack;
    if (packs > 0) {
      this.qty = Math.addExact(this.qty, packs);
      if (paid) {
        this.paidQty = Math.addExact(this.paidQty, packs);
      }
    }
    this.looseQty = total % this.unitsPerPack;
    this.loosePaid = this.looseQty > 0 && paid;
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

  public boolean isSellLoose() {
    return sellLoose;
  }

  public Integer getUnitsPerPack() {
    return unitsPerPack;
  }

  public int getLooseQty() {
    return looseQty;
  }

  public boolean isLoosePaid() {
    return loosePaid;
  }
}
