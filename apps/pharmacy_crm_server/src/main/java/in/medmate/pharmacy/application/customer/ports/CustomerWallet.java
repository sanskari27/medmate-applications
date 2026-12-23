package in.medmate.pharmacy.application.customer.ports;

import java.util.UUID;

public interface CustomerWallet {

  /** Credits a delivered order. The first one also pays the referral to both customers. */
  /** A referral pays only when the first order earns it. */
  void reward(UUID accountId, UUID orderId, boolean earnsReferral);

  /** Returns the credit a cancelled order had used. */
  void refund(UUID accountId, UUID orderId, int amount);

  int debit(UUID accountId, int amount);
}
