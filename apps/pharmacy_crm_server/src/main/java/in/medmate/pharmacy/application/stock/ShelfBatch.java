package in.medmate.pharmacy.application.stock;

import java.math.BigDecimal;

public record ShelfBatch(
    String productId,
    String name,
    String composition,
    boolean prescriptionRequired,
    String batchNo,
    String expiry,
    int qty,
    BigDecimal rate,
    BigDecimal mrp,
    int gst,
    BigDecimal onlinePrice,
    boolean sellLoose,
    int looseQty,
    Integer unitsPerPack) {

  public ShelfBatch(
      String productId,
      String name,
      String composition,
      boolean prescriptionRequired,
      String batchNo,
      String expiry,
      int qty,
      BigDecimal rate,
      BigDecimal mrp,
      int gst,
      BigDecimal onlinePrice) {
    this(
        productId,
        name,
        composition,
        prescriptionRequired,
        batchNo,
        expiry,
        qty,
        rate,
        mrp,
        gst,
        onlinePrice,
        false,
        0,
        null);
  }
}
