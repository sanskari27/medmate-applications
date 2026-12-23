package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

@Service
public class OrderRewards {

  private final CustomerWallet wallet;
  private final CustomerOrderLineRepository lines;

  public OrderRewards(CustomerWallet wallet, CustomerOrderLineRepository lines) {
    this.wallet = wallet;
    this.lines = lines;
  }

  /** Runs in the delivery transaction. A reward at checkout could be kept by cancelling. */
  public void grant(CustomerOrder order) {
    if (order.isRewardGranted()) {
      return;
    }
    BigDecimal health = BigDecimal.ZERO;
    for (CustomerOrderLine line : lines.findByOrderIdOrderByIdAsc(order.getId())) {
      if (!line.isRequiresPrescription()) {
        health = health.add(line.getLineTotal());
      }
    }
    wallet.reward(
        order.getAccountId(), order.getId(), health.compareTo(OrderRules.REFERRAL_ABOVE) > 0);
    order.setRewardGranted(true);
  }
}
