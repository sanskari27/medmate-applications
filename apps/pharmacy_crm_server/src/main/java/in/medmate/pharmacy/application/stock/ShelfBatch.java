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
    BigDecimal onlinePrice) {}
