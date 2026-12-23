package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.application.orders.ports.Payments.Refund;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

@Service
public class OrderRefunds {

  private final Payments payments;
  private final CustomerOrderRepository orders;

  public OrderRefunds(Payments payments, CustomerOrderRepository orders) {
    this.payments = payments;
    this.orders = orders;
  }

  public void refundCapture(CustomerOrder order, boolean keepFee) {
    if (OrderRules.REFUNDED.equals(order.getPaymentStatus())) {
      return;
    }
    BigDecimal amount =
        OrderRules.refundAmount(
            order.getPaymentMethod(),
            OrderRules.PAID,
            order.getPayable(),
            keepFee ? order.getPlatformFee() : null);
    if (amount == null) {
      return;
    }
    if (amount.signum() > 0) {
      String cashfreeId = cashfreeId(order);
      if (cashfreeId == null) {
        throw ApiException.badRequest("Order has no Cashfree payment");
      }
      payments.refund(new Refund(OrderRules.refundId(order.getId()), cashfreeId, amount));
    }
    order.setPaymentStatus(OrderRules.REFUNDED);
    order.setPaymentSessionId(null);
  }

  private String cashfreeId(CustomerOrder order) {
    if (order.getCashfreeOrderId() != null) {
      return order.getCashfreeOrderId();
    }
    for (CustomerOrder sibling :
        orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(
            order.getAccountId(), order.getCheckoutKey())) {
      if (sibling.getCashfreeOrderId() != null) {
        return sibling.getCashfreeOrderId();
      }
    }
    return null;
  }
}
