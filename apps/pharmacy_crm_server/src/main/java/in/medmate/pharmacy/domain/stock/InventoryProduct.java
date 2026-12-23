package in.medmate.pharmacy.domain.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "inventory_product")
public class InventoryProduct {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(columnDefinition = "text")
  private String marketer;

  @Column(columnDefinition = "text")
  private String composition;

  @Column(columnDefinition = "text")
  private String form;

  @Column(columnDefinition = "text")
  private String pack;

  @Column(columnDefinition = "text")
  private String type;

  @Column(name = "reorder_level", nullable = false)
  private int reorderLevel;

  @Column(columnDefinition = "text")
  private String rack;

  @Column(name = "rack_alt", columnDefinition = "text")
  private String rackAlt;

  @Column(name = "prescription_required", nullable = false)
  private boolean prescriptionRequired;

  @Column(columnDefinition = "text")
  private String hsn;

  @Column(name = "online_mrp", precision = 14, scale = 2)
  private BigDecimal onlineMrp;

  @Column(name = "online_price", precision = 14, scale = 2)
  private BigDecimal onlinePrice;

  @Column(name = "packaging_type", columnDefinition = "text")
  private String packagingType;

  @Column(name = "qty_amount")
  private BigDecimal qtyAmount;

  @Column(name = "qty_unit", columnDefinition = "text")
  private String qtyUnit;

  @Column(name = "loosely_sellable", nullable = false)
  private boolean looselySellable;

  @Column(name = "sell_loose", nullable = false)
  private boolean sellLoose;

  @Column(name = "online_sellable", nullable = false)
  private boolean onlineSellable;

  @Column(name = "units_per_pack")
  private Integer unitsPerPack;

  protected InventoryProduct() {}

  public static InventoryProduct create(
      UUID pharmacyId,
      String productId,
      String name,
      String marketer,
      String composition,
      String form,
      String pack,
      String type,
      boolean prescriptionRequired,
      int reorderLevel) {
    InventoryProduct row = new InventoryProduct();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.productId = productId;
    row.reorderLevel = reorderLevel;
    row.onlineSellable = true;
    row.refresh(name, marketer, composition, form, pack, type, prescriptionRequired);
    return row;
  }

  public void refresh(
      String name,
      String marketer,
      String composition,
      String form,
      String pack,
      String type,
      boolean prescriptionRequired) {
    this.name = name;
    this.marketer = marketer;
    this.composition = composition;
    this.form = form;
    this.pack = pack;
    this.type = type;
    this.prescriptionRequired = prescriptionRequired;
  }

  public void catalog(
      String packagingType,
      BigDecimal qtyAmount,
      String qtyUnit,
      boolean looselySellable,
      boolean firstImport,
      boolean openLooseRemains) {
    this.packagingType = packagingType;
    this.qtyAmount = qtyAmount;
    this.qtyUnit = qtyUnit;
    this.looselySellable = looselySellable;
    Integer packSize = StockRules.packSize(qtyAmount);
    if (firstImport || !openLooseRemains) {
      this.unitsPerPack = packSize;
    }
    if (firstImport) {
      this.sellLoose = looselySellable && this.unitsPerPack != null;
    } else if (!looselySellable || this.unitsPerPack == null) {
      this.sellLoose = false;
    }
  }

  public void sellLoose(boolean on) {
    if (on && (!looselySellable || unitsPerPack == null)) {
      throw new StockRules.Invalid(StockRules.LOOSE_OFF);
    }
    this.sellLoose = on;
  }

  public void reorder(int level) {
    this.reorderLevel = level;
  }

  public void hsn(String code) {
    this.hsn = code;
  }

  public void online(BigDecimal mrp, BigDecimal price) {
    this.onlineMrp = mrp;
    this.onlinePrice = price;
  }

  /** The online price can never be above the price printed on a pack in stock. */
  public void capOnline(BigDecimal printed) {
    if (this.onlineMrp != null && this.onlineMrp.compareTo(printed) > 0) {
      this.onlineMrp = printed;
      this.onlinePrice = this.onlinePrice.min(printed);
    }
  }

  public void onlineSellable(boolean on) {
    this.onlineSellable = on;
  }

  public void locate(String rack, String rackAlt) {
    this.rack = rack;
    this.rackAlt = rackAlt;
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

  public String getMarketer() {
    return marketer;
  }

  public String getComposition() {
    return composition;
  }

  public String getForm() {
    return form;
  }

  public String getPack() {
    return pack;
  }

  public String getType() {
    return type;
  }

  public int getReorderLevel() {
    return reorderLevel;
  }

  public String getRack() {
    return rack;
  }

  public String getRackAlt() {
    return rackAlt;
  }

  public boolean isPrescriptionRequired() {
    return prescriptionRequired;
  }

  public String getHsn() {
    return hsn;
  }

  public BigDecimal getOnlineMrp() {
    return onlineMrp;
  }

  public BigDecimal getOnlinePrice() {
    return onlinePrice;
  }

  public String getPackagingType() {
    return packagingType;
  }

  public BigDecimal getQtyAmount() {
    return qtyAmount;
  }

  public String getQtyUnit() {
    return qtyUnit;
  }

  public boolean isLooselySellable() {
    return looselySellable;
  }

  public boolean isSellLoose() {
    return sellLoose;
  }

  public boolean isOnlineSellable() {
    return onlineSellable;
  }

  public Integer getUnitsPerPack() {
    return unitsPerPack;
  }
}
