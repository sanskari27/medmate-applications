package in.medmate.pharmacy.domain.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_movement")
public class InventoryMovement {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(name = "batch_no", nullable = false, columnDefinition = "text")
  private String batchNo;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(nullable = false)
  private int qty;

  @Column(name = "free_qty", nullable = false)
  private int freeQty;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal rate;

  @Column(name = "document_code", nullable = false, columnDefinition = "text")
  private String documentCode;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  @Column(name = "loose_paid_qty", nullable = false)
  private int loosePaidQty;

  @Column(name = "loose_free_qty", nullable = false)
  private int looseFreeQty;

  protected InventoryMovement() {}

  public static InventoryMovement create(
      UUID pharmacyId,
      String productId,
      String batchNo,
      String kind,
      int qty,
      int freeQty,
      BigDecimal rate,
      String documentCode,
      UUID actorAccountId,
      Instant recordedAt) {
    return create(
        pharmacyId,
        productId,
        batchNo,
        kind,
        qty,
        freeQty,
        rate,
        documentCode,
        actorAccountId,
        recordedAt,
        0,
        0);
  }

  public static InventoryMovement create(
      UUID pharmacyId,
      String productId,
      String batchNo,
      String kind,
      int qty,
      int freeQty,
      BigDecimal rate,
      String documentCode,
      UUID actorAccountId,
      Instant recordedAt,
      int loosePaidQty,
      int looseFreeQty) {
    InventoryMovement row = new InventoryMovement();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.productId = productId;
    row.batchNo = batchNo;
    row.kind = kind;
    row.qty = qty;
    row.freeQty = freeQty;
    row.rate = rate;
    row.documentCode = documentCode;
    row.actorAccountId = actorAccountId;
    row.recordedAt = recordedAt;
    row.loosePaidQty = loosePaidQty;
    row.looseFreeQty = looseFreeQty;
    return row;
  }

  public String getProductId() {
    return productId;
  }

  public String getBatchNo() {
    return batchNo;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public String getKind() {
    return kind;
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

  public String getDocumentCode() {
    return documentCode;
  }

  public int getLoosePaidQty() {
    return loosePaidQty;
  }

  public int getLooseFreeQty() {
    return looseFreeQty;
  }
}
