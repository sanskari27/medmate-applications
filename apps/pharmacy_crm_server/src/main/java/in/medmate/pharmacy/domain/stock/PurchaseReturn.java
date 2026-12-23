package in.medmate.pharmacy.domain.stock;

import in.medmate.pharmacy.domain.stock.StockRules.Bill;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "purchase_return")
public class PurchaseReturn {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(name = "code_number", nullable = false)
  private int codeNumber;

  @Column(name = "purchase_id", nullable = false)
  private UUID purchaseId;

  @Column(name = "purchase_code", nullable = false, columnDefinition = "text")
  private String purchaseCode;

  @Column(name = "distributor_code", nullable = false, columnDefinition = "text")
  private String distributorCode;

  @Column(name = "invoice_no", nullable = false, columnDefinition = "text")
  private String invoiceNo;

  @Column(name = "invoice_date", nullable = false)
  private LocalDate invoiceDate;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal taxable;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal gst;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal total;

  @Column(name = "ledger_amount", nullable = false)
  private int ledgerAmount;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  @Column(columnDefinition = "text")
  private String reason;

  @Column(name = "idempotency_key", columnDefinition = "text")
  private String idempotencyKey;

  protected PurchaseReturn() {}

  public void keyed(String key) {
    this.idempotencyKey = key;
  }

  public static PurchaseReturn create(
      UUID pharmacyId,
      int codeNumber,
      Purchase purchase,
      Bill bill,
      UUID actorAccountId,
      Instant recordedAt,
      String reason) {
    PurchaseReturn row = new PurchaseReturn();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.codeNumber = codeNumber;
    row.code = StockRules.code("RET", codeNumber);
    row.purchaseId = purchase.getId();
    row.purchaseCode = purchase.getCode();
    row.distributorCode = purchase.getDistributorCode();
    row.invoiceNo = purchase.getInvoiceNo();
    row.invoiceDate = purchase.getInvoiceDate();
    row.taxable = bill.taxable();
    row.gst = bill.gst();
    row.total = bill.total();
    row.ledgerAmount = bill.ledgerRupees();
    row.actorAccountId = actorAccountId;
    row.recordedAt = recordedAt;
    row.reason = reason;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getCode() {
    return code;
  }

  public UUID getPurchaseId() {
    return purchaseId;
  }

  public String getPurchaseCode() {
    return purchaseCode;
  }

  public String getDistributorCode() {
    return distributorCode;
  }

  public String getInvoiceNo() {
    return invoiceNo;
  }

  public LocalDate getInvoiceDate() {
    return invoiceDate;
  }

  public BigDecimal getTaxable() {
    return taxable;
  }

  public BigDecimal getGst() {
    return gst;
  }

  public BigDecimal getTotal() {
    return total;
  }

  public int getLedgerAmount() {
    return ledgerAmount;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }

  public String getReason() {
    return reason;
  }
}
