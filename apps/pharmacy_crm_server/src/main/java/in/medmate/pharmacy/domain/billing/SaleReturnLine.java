package in.medmate.pharmacy.domain.billing;

import in.medmate.pharmacy.domain.billing.BillRules.Take;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "sale_return_line")
public class SaleReturnLine {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(name = "return_id", nullable = false)
  private UUID returnId;

  @Column(nullable = false)
  private int position;

  @Column(name = "bill_position", nullable = false)
  private int billPosition;

  @Column(nullable = false)
  private int qty;

  @Column(name = "loose_qty", nullable = false)
  private int looseQty;

  @Column(name = "loose_paid_qty", nullable = false)
  private int loosePaidQty;

  @Column(name = "loose_free_qty", nullable = false)
  private int looseFreeQty;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  protected SaleReturnLine() {}

  public static SaleReturnLine create(UUID pharmacyId, UUID returnId, Take take) {
    SaleReturnLine row = new SaleReturnLine();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.returnId = returnId;
    row.position = take.position();
    row.billPosition = take.billPosition();
    row.qty = take.qty();
    row.looseQty = take.looseQty();
    row.loosePaidQty = take.loosePaidQty();
    row.looseFreeQty = take.looseFreeQty();
    row.amount = take.amount();
    return row;
  }

  public UUID getReturnId() {
    return returnId;
  }

  public int getPosition() {
    return position;
  }

  public int getBillPosition() {
    return billPosition;
  }

  public int getQty() {
    return qty;
  }

  public int getLooseQty() {
    return looseQty;
  }

  public BigDecimal getAmount() {
    return amount;
  }
}
