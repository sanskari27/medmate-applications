package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.coupons.CouponRedemptionRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The only way an order is cancelled. It gives back the payment, the wallet credit, the coupon use
 * and any billed stock. The caller holds the order lock and has checked the status.
 */
@Component
public class OrderCancellation {

  private final CustomerOrderRepository orders;
  private final CustomerOrderPharmacyRepository shops;
  private final CouponRedemptionRepository redemptions;
  private final CustomerWallet wallet;
  private final BillingService billing;
  private final OrderRefunds refunds;
  private final OrderBook book;

  public OrderCancellation(
      CustomerOrderRepository orders,
      CustomerOrderPharmacyRepository shops,
      CouponRedemptionRepository redemptions,
      CustomerWallet wallet,
      BillingService billing,
      OrderRefunds refunds,
      OrderBook book) {
    this.orders = orders;
    this.shops = shops;
    this.redemptions = redemptions;
    this.wallet = wallet;
    this.billing = billing;
    this.refunds = refunds;
    this.book = book;
  }

  /** Only a customer who changes their mind pays the platform fee. */
  public void byCustomer(CustomerOrder order) {
    cancel(order, null, order.getAccountId(), true);
  }

  public void byOthers(CustomerOrder order, String note, UUID actorId) {
    cancel(order, note, actorId, false);
  }

  private void cancel(CustomerOrder order, String note, UUID actorId, boolean keepFee) {
    // Shop before wallet, as in checkout. The other order could deadlock with one.
    for (CustomerOrderPharmacy shop : shops.findByOrderIdOrderByPharmacyIdAsc(order.getId())) {
      billing.reverseOnline(shop.getPharmacyId(), order.getId(), actorId);
    }
    if (OrderRules.PAID.equals(order.getPaymentStatus())) {
      refunds.refundCapture(order, keepFee);
    }
    if (order.getWalletSpent() > 0) {
      wallet.refund(order.getAccountId(), order.getId(), order.getWalletSpent());
    }
    book.move(order, OrderRules.CANCELLED, note, actorId);
    boolean live =
        orders
            .findByAccountIdAndCheckoutKeyOrderByIdAsc(order.getAccountId(), order.getCheckoutKey())
            .stream()
            .anyMatch(sibling -> !OrderRules.CANCELLED.equals(sibling.getStatus()));
    if (!live) {
      redemptions.deleteByCustomerIdAndIdempotencyKey(order.getAccountId(), order.getCheckoutKey());
    }
  }
}
