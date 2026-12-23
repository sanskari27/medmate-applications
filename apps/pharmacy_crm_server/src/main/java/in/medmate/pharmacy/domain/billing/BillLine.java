package in.medmate.pharmacy.domain.billing;

import in.medmate.pharmacy.domain.billing.BillRules.PricedLine;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "bill_line")
public class BillLine {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "bill_id", nullable = false)
  private UUID billId;

  @Column(nullable = false)
  private int position;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(columnDefinition = "text")
  private String composition;

  @Column(name = "batch_no", nullable = false, columnDefinition = "text")
  private String batchNo;

  @Column(nullable = false, columnDefinition = "text")
  private String expiry;

  @Column(nullable = false)
  private int qty;

  @Column(name = "returned_qty", nullable = false)
  private int returnedQty;

  @Column(name = "loose_qty", nullable = false)
  private int looseQty;

  @Column(name = "returned_loose_qty", nullable = false)
  private int returnedLooseQty;

  @Column(name = "loose_unit_price", precision = 14, scale = 2)
  private BigDecimal looseUnitPrice;

  @Column(name = "loose_paid_qty", nullable = false)
  private int loosePaidQty;

  @Column(name = "loose_free_qty", nullable = false)
  private int looseFreeQty;

  @Column(name = "paid_qty")
  private Integer paidQty;

  @Column(name = "free_qty")
  private Integer freeQty;

  @Column(columnDefinition = "text")
  private String hsn;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal mrp;

  @Column(name = "unit_price", nullable = false, precision = 14, scale = 2)
  private BigDecimal unitPrice;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal rate;

  @Column(nullable = false)
  private int gst;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal discount;

  @Column(name = "offer_id", columnDefinition = "text")
  private String offerId;

  @Column(name = "offer_title", columnDefinition = "text")
  private String offerTitle;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(name = "prescription_required", nullable = false)
  private boolean prescriptionRequired;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal taxable;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal tax;

  protected BillLine() {}

  public static BillLine create(UUID pharmacyId, UUID billId, PricedLine line, BigDecimal rate) {
    return create(pharmacyId, billId, line, rate, null, line.qty(), 0);
  }

  public static BillLine create(
      UUID pharmacyId,
      UUID billId,
      PricedLine line,
      BigDecimal rate,
      String hsn,
      int paidQty,
      int freeQty) {
    return create(pharmacyId, billId, line, rate, hsn, paidQty, freeQty, 0, 0);
  }

  public static BillLine create(
      UUID pharmacyId,
      UUID billId,
      PricedLine line,
      BigDecimal rate,
      String hsn,
      int paidQty,
      int freeQty,
      int loosePaidQty,
      int looseFreeQty) {
    BillLine row = new BillLine();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.billId = billId;
    row.position = line.position();
    row.productId = line.productId();
    row.name = line.name();
    row.composition = line.composition();
    row.batchNo = line.batchNo();
    row.expiry = line.expiry();
    row.qty = line.qty();
    row.returnedQty = 0;
    row.looseQty = line.looseQty();
    row.returnedLooseQty = 0;
    row.looseUnitPrice = line.looseUnitPrice();
    row.loosePaidQty = loosePaidQty;
    row.looseFreeQty = looseFreeQty;
    row.paidQty = paidQty;
    row.freeQty = freeQty;
    row.hsn = hsn;
    row.mrp = line.mrp();
    row.unitPrice = line.unitPrice();
    row.rate = rate;
    row.gst = line.gst();
    row.taxable = BillRules.taxable(line.amount(), line.gst());
    row.tax = line.amount().subtract(row.taxable);
    row.discount = line.discount();
    row.offerId = line.offerId();
    row.offerTitle = line.offerTitle();
    row.amount = line.amount();
    row.prescriptionRequired = line.prescription();
    return row;
  }

  public void addReturned(int more, int tablets) {
    this.returnedQty += more;
    this.returnedLooseQty += tablets;
  }

  public boolean isPrescriptionRequired() {
    return prescriptionRequired;
  }

  public UUID getId() {
    return id;
  }

  public UUID getBillId() {
    return billId;
  }

  public int getPosition() {
    return position;
  }

  public String getProductId() {
    return productId;
  }

  public String getName() {
    return name;
  }

  public String getComposition() {
    return composition;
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

  public int getReturnedQty() {
    return returnedQty;
  }

  public int getLooseQty() {
    return looseQty;
  }

  public int getReturnedLooseQty() {
    return returnedLooseQty;
  }

  public BigDecimal getLooseUnitPrice() {
    return looseUnitPrice;
  }

  public int getLoosePaidQty() {
    return loosePaidQty;
  }

  public int getLooseFreeQty() {
    return looseFreeQty;
  }

  public Integer getPaidQty() {
    return paidQty;
  }

  public Integer getFreeQty() {
    return freeQty;
  }

  public String getHsn() {
    return hsn;
  }

  public BigDecimal getMrp() {
    return mrp;
  }

  public BigDecimal getUnitPrice() {
    return unitPrice;
  }

  public BigDecimal getRate() {
    return rate;
  }

  public int getGst() {
    return gst;
  }

  public BigDecimal getDiscount() {
    return discount;
  }

  public String getOfferId() {
    return offerId;
  }

  public String getOfferTitle() {
    return offerTitle;
  }

  public BigDecimal getAmount() {
    return amount;
  }
}
