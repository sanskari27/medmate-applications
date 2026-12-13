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
    int gst) {}
