package in.medmate.pharmacy.domain.stock;

import java.math.BigDecimal;

public record BatchFact(
    String productId,
    String batchNo,
    String expiry,
    int qty,
    int paidQty,
    BigDecimal rate,
    BigDecimal mrp,
    int gst,
    boolean sellLoose,
    Integer unitsPerPack,
    int looseQty,
    boolean loosePaid) {

  public BatchFact(
      String productId,
      String batchNo,
      String expiry,
      int qty,
      int paidQty,
      BigDecimal rate,
      BigDecimal mrp,
      int gst) {
    this(productId, batchNo, expiry, qty, paidQty, rate, mrp, gst, false, null, 0, false);
  }
}
