package in.medmate.pharmacy.persistence.approvals;

import java.math.BigDecimal;
import java.time.Instant;

/** One payment that was made. */
public interface PaidOnce {
  BigDecimal getAmount();

  Instant getAt();
}
