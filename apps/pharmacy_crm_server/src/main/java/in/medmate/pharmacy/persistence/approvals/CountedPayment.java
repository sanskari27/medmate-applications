package in.medmate.pharmacy.persistence.approvals;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One payment that counts against what one person can pay to the same receiver. */
public interface CountedPayment {

  BigDecimal getAmount();

  /** {@code paid}, or how far the payment is. */
  String getState();

  /** When it was marked as paid. Before that, when it came into its state. */
  Instant getAt();

  /** Who brought it into its state, null when that was the approver. */
  UUID getPaidBy();

  /** The request, or null when one person paid it alone. */
  UUID getApprovalId();
}
