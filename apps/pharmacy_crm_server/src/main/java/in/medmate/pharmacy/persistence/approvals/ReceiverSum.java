package in.medmate.pharmacy.persistence.approvals;

import java.math.BigDecimal;
import java.util.UUID;

/** Money for one receiver. */
public interface ReceiverSum {
  UUID getReceiverId();

  BigDecimal getAmount();
}
