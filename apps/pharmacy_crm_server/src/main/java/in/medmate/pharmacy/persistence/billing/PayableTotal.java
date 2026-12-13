package in.medmate.pharmacy.persistence.billing;

import java.math.BigDecimal;
import java.util.UUID;

public record PayableTotal(UUID pharmacyId, BigDecimal total) {}
