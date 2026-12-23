package in.medmate.pharmacy.domain.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One batch that was changed by hand. Rows are only added, never changed. */
@Entity
@Table(name = "stock_adjustment")
public class StockAdjustment {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(name = "code_number", nullable = false)
  private int codeNumber;

  @Column(nullable = false)
  private int position;

  @Column(name = "idempotency_key", nullable = false, columnDefinition = "text")
  private String idempotencyKey;

  @Column(nullable = false, columnDefinition = "text")
  private String reason;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(name = "batch_no", nullable = false, columnDefinition = "text")
  private String batchNo;

  @Column(name = "qty_before", nullable = false)
  private int qtyBefore;

  @Column(name = "qty_after", nullable = false)
  private int qtyAfter;

  @Column(name = "loose_before", nullable = false)
  private int looseBefore;

  @Column(name = "loose_after", nullable = false)
  private int looseAfter;

  @Column(name = "expiry_before", columnDefinition = "text")
  private String expiryBefore;

  @Column(name = "expiry_after", nullable = false, columnDefinition = "text")
  private String expiryAfter;

  @Column(name = "rate_before", precision = 14, scale = 2)
  private BigDecimal rateBefore;

  @Column(name = "rate_after", nullable = false, precision = 14, scale = 2)
  private BigDecimal rateAfter;

  @Column(name = "mrp_before", precision = 14, scale = 2)
  private BigDecimal mrpBefore;

  @Column(name = "mrp_after", nullable = false, precision = 14, scale = 2)
  private BigDecimal mrpAfter;

  @Column(name = "gst_before")
  private Integer gstBefore;

  @Column(name = "gst_after", nullable = false)
  private int gstAfter;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected StockAdjustment() {}

  /** The request that a row belongs to. */
  public record Paper(
      UUID pharmacyId, int number, String key, String reason, String note, UUID actor, Instant at) {
    public String code() {
      return StockRules.code("ADJ", number);
    }
  }

  /** Reads the batch before it is changed. A new batch has nothing before. */
  public static StockAdjustment open(Paper paper, int position, InventoryBatch before) {
    StockAdjustment row = new StockAdjustment();
    row.id = UUID.randomUUID();
    row.pharmacyId = paper.pharmacyId();
    row.code = paper.code();
    row.codeNumber = paper.number();
    row.position = position;
    row.idempotencyKey = paper.key();
    row.reason = paper.reason();
    row.note = paper.note();
    row.actorAccountId = paper.actor();
    row.recordedAt = paper.at();
    if (before != null) {
      row.qtyBefore = before.getQty();
      row.looseBefore = before.getLooseQty();
      row.expiryBefore = before.getExpiry();
      row.rateBefore = before.getRate();
      row.mrpBefore = before.getMrp();
      row.gstBefore = before.getGst();
    }
    return row;
  }

  public StockAdjustment close(InventoryBatch after) {
    this.productId = after.getProductId();
    this.batchNo = after.getBatchNo();
    this.qtyAfter = after.getQty();
    this.looseAfter = after.getLooseQty();
    this.expiryAfter = after.getExpiry();
    this.rateAfter = after.getRate();
    this.mrpAfter = after.getMrp();
    this.gstAfter = after.getGst();
    return this;
  }

  public String getCode() {
    return code;
  }

  public String getReason() {
    return reason;
  }

  public String getNote() {
    return note;
  }

  public String getProductId() {
    return productId;
  }

  public String getBatchNo() {
    return batchNo;
  }

  public int getQtyBefore() {
    return qtyBefore;
  }

  public int getQtyAfter() {
    return qtyAfter;
  }

  public int getLooseBefore() {
    return looseBefore;
  }

  public int getLooseAfter() {
    return looseAfter;
  }

  public String getExpiryBefore() {
    return expiryBefore;
  }

  public String getExpiryAfter() {
    return expiryAfter;
  }

  public BigDecimal getRateBefore() {
    return rateBefore;
  }

  public BigDecimal getRateAfter() {
    return rateAfter;
  }

  public BigDecimal getMrpBefore() {
    return mrpBefore;
  }

  public BigDecimal getMrpAfter() {
    return mrpAfter;
  }

  public Integer getGstBefore() {
    return gstBefore;
  }

  public int getGstAfter() {
    return gstAfter;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
