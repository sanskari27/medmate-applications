package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentSettlement {

  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final PrescriptionStatus prescriptions;
  private final OrderRefunds refunds;
  private final OrderBook book;
  private final OrderRewards rewards;
  private final AppClock clock;

  public PaymentSettlement(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      PrescriptionStatus prescriptions,
      OrderRefunds refunds,
      OrderBook book,
      OrderRewards rewards,
      AppClock clock) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.prescriptions = prescriptions;
    this.refunds = refunds;
    this.book = book;
    this.rewards = rewards;
    this.clock = clock;
  }

  @Transactional
  public void apply(UUID orderId, BigDecimal amount, String status) {
    CustomerOrder order = orders.lock(orderId).orElse(null);
    if (order == null) {
      return;
    }
    if (!OrderRules.sameMoney(order.getPayable(), amount)) {
      throw ApiException.badRequest(OrderRules.AMOUNT);
    }
    switch (OrderRules.capture(order.getStatus())) {
      case REFUND -> refundPaid(order, status);
      case SETTLE -> settle(order, status);
      case IGNORE -> {}
    }
  }

  private void refundPaid(CustomerOrder order, String status) {
    if (!OrderRules.PAID.equals(status)) {
      return;
    }
    refunds.refundCapture(order);
    orders.save(order);
  }

  private void settle(CustomerOrder order, String status) {
    if (OrderRules.FAILED.equals(status)) {
      order.setPaymentStatus(OrderRules.FAILED);
      order.setPaymentSessionId(null);
      order.setUpdatedAt(clock.instant());
      orders.save(order);
      return;
    }
    if (!OrderRules.PAID.equals(status)) {
      return;
    }
    order.setPaymentStatus(OrderRules.PAID);
    order.setPaymentSessionId(null);
    List<CustomerOrderPharmacy> shares = shops.findByOrderIdOrderByPharmacyIdAsc(order.getId());
    if (shares.size() > 1) {
      spawn(order, shares);
      return;
    }
    advance(order);
  }

  private void spawn(CustomerOrder order, List<CustomerOrderPharmacy> shares) {
    List<CustomerOrderPharmacy> ordered = new ArrayList<>(shares);
    ordered.sort(Comparator.comparing(shop -> shop.getPharmacyId().toString()));
    List<UUID> created = new ArrayList<>();
    for (int index = 1; index < ordered.size(); index++) {
      CustomerOrderPharmacy shop = ordered.get(index);
      CustomerOrder sibling =
          CustomerOrder.open(
              UUID.randomUUID(),
              order.getAccountId(),
              order.getCheckoutKey(),
              order.getAddressId(),
              order.getPaymentMethod(),
              order.getDeliveryType(),
              order.getCouponCode(),
              order.getPrescriptionUploadId(),
              OrderRules.PAYMENT_PENDING,
              OrderRules.PAID,
              shop.getMerchandise(),
              BigDecimal.ZERO.setScale(2),
              shop.getDiscount(),
              shop.getPlatformFee(),
              shop.getExtraFee(),
              shop.getPayable(),
              shop.getWalletSpent(),
              order.getPatientName(),
              order.getPatientPhone(),
              order.getCustomerLatitude(),
              order.getCustomerLongitude(),
              OrderRules.otp(new java.security.SecureRandom()),
              clock.instant());
      orders.save(sibling);
      shop.setOrderId(sibling.getId());
      shops.save(shop);
      for (CustomerOrderLine line : lines.findByOrderIdOrderByIdAsc(order.getId())) {
        if (shop.getPharmacyId().equals(line.getPharmacyId())) {
          line.setOrderId(sibling.getId());
          lines.save(line);
        }
      }
      advance(sibling);
      created.add(sibling.getId());
    }
    CustomerOrderPharmacy first = ordered.get(0);
    order.money(
        first.getMerchandise(),
        first.getDiscount(),
        first.getPlatformFee(),
        first.getExtraFee(),
        first.getPayable(),
        first.getWalletSpent());
    advance(order);
    rewards.schedule(created);
  }

  private void advance(CustomerOrder order) {
    boolean prescription = false;
    for (CustomerOrderLine line : lines.findByOrderIdOrderByIdAsc(order.getId())) {
      if (line.isRequiresPrescription()) {
        prescription = true;
      }
    }
    boolean covered =
        OrderRules.covered(prescriptions.of(order.getAccountId(), order.getPrescriptionUploadId()));
    book.move(order, OrderRules.opening(prescription, covered), null);
  }
}
