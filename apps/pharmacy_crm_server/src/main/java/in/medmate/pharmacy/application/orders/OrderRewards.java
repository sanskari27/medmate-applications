package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class OrderRewards {

  private final CustomerOrderRepository orders;
  private final CustomerWallet wallet;
  private final AppClock clock;
  private final ObjectProvider<OrderRewards> self;

  public OrderRewards(
      CustomerOrderRepository orders,
      CustomerWallet wallet,
      AppClock clock,
      ObjectProvider<OrderRewards> self) {
    this.orders = orders;
    this.wallet = wallet;
    this.clock = clock;
    this.self = self;
  }

  public void schedule(List<UUID> ids) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              self.getObject().grant(ids);
            }
          });
      return;
    }
    grant(ids);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void grant(List<UUID> ids) {
    for (UUID id : ids) {
      CustomerOrder order = orders.lock(id).orElse(null);
      if (order == null || order.isRewardGranted()) {
        continue;
      }
      wallet.credit(order.getAccountId(), "order", OrderRules.REWARD);
      order.setRewardGranted(true);
      order.setUpdatedAt(clock.instant());
      orders.save(order);
    }
  }
}
