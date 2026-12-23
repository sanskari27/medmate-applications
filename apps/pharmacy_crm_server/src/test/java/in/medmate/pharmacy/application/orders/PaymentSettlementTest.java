package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.application.orders.ports.Payments.Refund;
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
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PaymentSettlementTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");

  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
  private final PrescriptionStatus prescriptions = mock(PrescriptionStatus.class);
  private final Payments payments = mock(Payments.class);
  private final OrderRefunds refunds = new OrderRefunds(payments, orders);
  private final OrderBook book = mock(OrderBook.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final PaymentSettlement settlement =
      new PaymentSettlement(
          orders, lines, shops, new PrescriptionCover(lines, prescriptions), refunds, book, clock);

  private final UUID orderId = UUID.fromString("00000000-0000-4000-8000-000000000010");
  private final UUID accountId = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

  @BeforeEach
  void lines() {
    when(lines.findByOrderIdOrderByIdAsc(any())).thenReturn(List.of());
    when(prescriptions.covers(any(), any(), any(), any()))
        .thenAnswer(invocation -> invocation.<Map<String, Integer>>getArgument(3).isEmpty());
    when(orders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(shops.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  void paidWebhookAfterCancelAsksThePortToRefund() {
    CustomerOrder order = card(OrderRules.CANCELLED, OrderRules.PENDING);
    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    settlement.apply(orderId, new BigDecimal("100.00"), OrderRules.PAID);
    ArgumentCaptor<Refund> refund = ArgumentCaptor.forClass(Refund.class);
    verify(payments).refund(refund.capture());
    assertThat(refund.getValue().amount()).isEqualByComparingTo("100.00");
    assertThat(refund.getValue().refundId()).isEqualTo(OrderRules.refundId(orderId));
    assertThat(order.getPaymentStatus()).isEqualTo(OrderRules.REFUNDED);
    assertThat(order.getStatus()).isEqualTo(OrderRules.CANCELLED);
    assertThat(order.getPaymentSessionId()).isNull();
  }

  @Test
  void settlementIgnoresAMissingOrderAndARepeatedRefund() {
    when(orders.lock(orderId)).thenReturn(Optional.empty());
    settlement.apply(orderId, BigDecimal.ONE, OrderRules.PAID);
    verify(payments, never()).refund(any());

    CustomerOrder refunded = card(OrderRules.CANCELLED, OrderRules.REFUNDED);
    when(orders.lock(orderId)).thenReturn(Optional.of(refunded));
    settlement.apply(orderId, new BigDecimal("100.00"), OrderRules.PAID);
    verify(payments, never()).refund(any());

    CustomerOrder delivered = card(OrderRules.DELIVERED, OrderRules.PAID);
    when(orders.lock(orderId)).thenReturn(Optional.of(delivered));
    settlement.apply(orderId, new BigDecimal("100.00"), OrderRules.PAID);
    assertThat(delivered.getStatus()).isEqualTo(OrderRules.DELIVERED);

    CustomerOrder cancelled = card(OrderRules.CANCELLED, OrderRules.PENDING);
    when(orders.lock(orderId)).thenReturn(Optional.of(cancelled));
    settlement.apply(orderId, new BigDecimal("100.00"), OrderRules.FAILED);
    verify(payments, never()).refund(any());
  }

  @Test
  void paidPendingOrderAdvancesAndAFailedPaymentStaysPending() {
    CustomerOrder pending = card(OrderRules.PAYMENT_PENDING, OrderRules.PENDING);
    when(orders.lock(orderId)).thenReturn(Optional.of(pending));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(shop(orderId)));
    when(lines.findByOrderIdOrderByIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    orderId,
                    UUID.randomUUID(),
                    "P1",
                    "Crocin",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    true)));
    when(prescriptions.covers(accountId, null, orderId, Map.of("P1", 1))).thenReturn(true);
    settlement.apply(orderId, new BigDecimal("100.00"), OrderRules.PAID);
    verify(book).move(pending, OrderRules.CONFIRMATION_PENDING, null);

    CustomerOrder failed = card(OrderRules.PAYMENT_PENDING, OrderRules.PENDING);
    when(orders.lock(orderId)).thenReturn(Optional.of(failed));
    settlement.apply(orderId, new BigDecimal("100.00"), OrderRules.FAILED);
    assertThat(failed.getPaymentStatus()).isEqualTo(OrderRules.FAILED);

    CustomerOrder weird = card(OrderRules.PAYMENT_PENDING, OrderRules.PENDING);
    when(orders.lock(orderId)).thenReturn(Optional.of(weird));
    settlement.apply(orderId, new BigDecimal("100.00"), "UNKNOWN");
    assertThat(weird.getPaymentStatus()).isEqualTo(OrderRules.PENDING);

    assertThatThrownBy(() -> settlement.apply(orderId, BigDecimal.ONE, OrderRules.PAID))
        .isInstanceOf(ApiException.class)
        .hasMessage(OrderRules.AMOUNT);
  }

  @Test
  void paidCheckoutSplitsOneOrderPerPharmacy() {
    CustomerOrder pending = card(OrderRules.PAYMENT_PENDING, OrderRules.PENDING);
    UUID firstPharmacy = UUID.fromString("00000000-0000-4000-8000-000000000001");
    UUID secondPharmacy = UUID.fromString("00000000-0000-4000-8000-000000000002");
    CustomerOrderPharmacy first = shop(orderId, firstPharmacy);
    CustomerOrderPharmacy second = shop(orderId, secondPharmacy);
    when(orders.lock(orderId)).thenReturn(Optional.of(pending));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(second, first));
    CustomerOrderLine kept =
        CustomerOrderLine.open(
            orderId, firstPharmacy, "A", "A", null, 1, BigDecimal.ONE, BigDecimal.ONE, false);
    CustomerOrderLine moved =
        CustomerOrderLine.open(
            orderId, secondPharmacy, "B", "B", null, 1, BigDecimal.ONE, BigDecimal.ONE, false);
    when(lines.findByOrderIdOrderByIdAsc(any()))
        .thenAnswer(
            invocation ->
                orderId.equals(invocation.getArgument(0)) ? List.of(kept, moved) : List.of());
    settlement.apply(orderId, new BigDecimal("100.00"), OrderRules.PAID);
    verify(book).move(pending, OrderRules.CONFIRMATION_PENDING, null);
    assertThat(second.getOrderId()).isNotEqualTo(orderId);
  }

  @Test
  void refundWithoutACashfreeIdLooksAtTheCheckoutThenFails() {
    CustomerOrder sibling = card(OrderRules.CANCELLED, OrderRules.PAID);
    sibling.setCashfreeOrderId(null);
    CustomerOrder payer = card(OrderRules.PAYMENT_PENDING, OrderRules.PAID);
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(accountId, "key"))
        .thenReturn(List.of(sibling, payer));
    refunds.refundCapture(sibling, true);
    verify(payments).refund(any());

    CustomerOrder alone = card(OrderRules.CANCELLED, OrderRules.PAID);
    alone.setCashfreeOrderId(null);
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(accountId, "key"))
        .thenReturn(List.of(alone));
    assertThatThrownBy(() -> refunds.refundCapture(alone, true))
        .isInstanceOf(ApiException.class)
        .hasMessage("Order has no Cashfree payment");

    CustomerOrder feeOnly = card(OrderRules.CANCELLED, OrderRules.PAID);
    feeOnly.money(
        new BigDecimal("10.00"),
        BigDecimal.ZERO,
        new BigDecimal("10.00"),
        BigDecimal.ZERO,
        new BigDecimal("10.00"),
        0);
    refunds.refundCapture(feeOnly, true);
    assertThat(feeOnly.getPaymentStatus()).isEqualTo(OrderRules.REFUNDED);

    CustomerOrder cod = cod();
    refunds.refundCapture(cod, true);
    assertThat(cod.getPaymentStatus()).isEqualTo(OrderRules.PENDING);
  }

  private CustomerOrder card(String status, String payment) {
    CustomerOrder order =
        CustomerOrder.open(
            orderId,
            accountId,
            "key",
            null,
            "CARD",
            "STANDARD",
            null,
            null,
            status,
            payment,
            new BigDecimal("100.00"),
            BigDecimal.ZERO.setScale(2),
            BigDecimal.ZERO.setScale(2),
            new BigDecimal("10.00"),
            BigDecimal.ZERO.setScale(2),
            new BigDecimal("100.00"),
            0,
            "Asha",
            "9800011122",
            12.9,
            77.5,
            "1234",
            NOW);
    order.setCashfreeOrderId(orderId.toString());
    order.setPaymentSessionId("sess");
    return order;
  }

  private CustomerOrder cod() {
    return CustomerOrder.open(
        UUID.randomUUID(),
        accountId,
        "key",
        null,
        "COD",
        "STANDARD",
        null,
        null,
        OrderRules.CANCELLED,
        OrderRules.PENDING,
        new BigDecimal("10.00"),
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ZERO.setScale(2),
        new BigDecimal("10.00"),
        0,
        "Asha",
        "9800011122",
        null,
        null,
        "1234",
        NOW);
  }

  private static CustomerOrderPharmacy shop(UUID order) {
    return shop(order, UUID.randomUUID());
  }

  private static CustomerOrderPharmacy shop(UUID order, UUID pharmacyId) {
    return CustomerOrderPharmacy.open(
        order,
        pharmacyId,
        "Shop",
        12.9,
        77.5,
        new BigDecimal("50.00"),
        BigDecimal.ZERO.setScale(2),
        new BigDecimal("5.00"),
        BigDecimal.ZERO.setScale(2),
        0,
        new BigDecimal("50.00"));
  }
}
