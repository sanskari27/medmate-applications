package in.medmate.pharmacy.domain.stock;

import java.math.BigDecimal;
import java.util.UUID;

public record OnlineOffer(
    UUID pharmacyId,
    String productId,
    BigDecimal onlineMrp,
    BigDecimal onlinePrice,
    boolean prescriptionRequired) {}
