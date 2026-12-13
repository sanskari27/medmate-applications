package in.medmate.pharmacy.application.customer.ports;

import java.util.UUID;

public interface CustomerWallet {

  void credit(UUID accountId, String kind, int amount);

  int debit(UUID accountId, int amount);
}
