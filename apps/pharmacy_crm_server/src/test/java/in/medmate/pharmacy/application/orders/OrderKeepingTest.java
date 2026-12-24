package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.application.notifications.PharmacyNotice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.application.riders.ports.RiderEarnings;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.coupons.CouponRedemptionRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderOfferRepository;
import in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderWorkRatesRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class OrderKeepingTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");

  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneOffset.UTC));
  private final UUID account = UUID.randomUUID();
  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);

  @Test
  void onlyAnOrderThatStillWaitsIsExpired() {
    OrderCancellation cancellation = mock(OrderCancellation.class);
    OrderExpiry expiry =
        new OrderExpiry(
            orders,
            cancellation,
            new TransactionTemplate(mock(PlatformTransactionManager.class)),
            clock,
            audit,
            Duration.ofMinutes(30),
            Duration.ofHours(24),
            Duration.ofHours(2));
    CustomerOrder stale = order(OrderRules.PAYMENT_PENDING, NOW.minusSeconds(3600));
    CustomerOrder paid = order(OrderRules.CONFIRMATION_PENDING, NOW.minusSeconds(3600));
    CustomerOrder touched = order(OrderRules.PAYMENT_PENDING, NOW);
    UUID gone = UUID.randomUUID();
    UUID broken = UUID.randomUUID();
    when(orders.lock(broken)).thenThrow(new IllegalStateException("broken"));
    List<UUID> ids = List.of(broken, gone, paid.getId(), touched.getId(), stale.getId());
    when(orders.staleIds(eq(OrderRules.PAYMENT_PENDING), any(), any())).thenReturn(ids);

    expiry.sweep();

    // A refund cannot be taken back, so the row comes first.
    InOrder steps = inOrder(audit, cancellation);
    steps.verify(audit).system(any());
    steps.verify(cancellation).byOthers(stale, "Payment was not completed in time", null);
    verify(cancellation, never()).byOthers(eq(paid), any(), any());
    verify(cancellation, never()).byOthers(eq(touched), any(), any());
  }

  @Test
  void onlyACoveredOrderGoesToThePharmacy() {
    PrescriptionCover cover = mock(PrescriptionCover.class);
    OrderBook book = mock(OrderBook.class);
    CustomerOrder covered = order(OrderRules.PRESCRIPTION_PENDING, NOW);
    CustomerOrder open = order(OrderRules.PRESCRIPTION_PENDING, NOW);
    CustomerOrder cancelled = order(OrderRules.CANCELLED, NOW);
    when(cover.covers(covered)).thenReturn(true);
    List<UUID> ids = List.of(UUID.randomUUID(), covered.getId(), open.getId(), cancelled.getId());
    when(orders.waitingOfCustomer(account, OrderRules.PRESCRIPTION_PENDING)).thenReturn(ids);

    new OrderRelease(orders, cover, book).ofCustomer(account);

    verify(book).move(covered, OrderRules.CONFIRMATION_PENDING, null);
    verify(book, never()).move(eq(open), any(), any());
    verify(book, never()).move(eq(cancelled), any(), any());
  }

  @Test
  void theCouponIsFreeAgainOnlyWhenTheWholeCheckoutIsCancelled() {
    CouponRedemptionRepository redemptions = mock(CouponRedemptionRepository.class);
    OrderRefunds refunds = mock(OrderRefunds.class);
    OrderCancellation cancellation =
        new OrderCancellation(
            orders,
            shops,
            redemptions,
            mock(CustomerWallet.class),
            mock(BillingService.class),
            refunds,
            mock(OrderBook.class));
    CustomerOrder paid = order(OrderRules.CANCELLED, NOW);
    when(paid.getPaymentStatus()).thenReturn(OrderRules.PAID);
    when(paid.getCheckoutKey()).thenReturn("one");
    CustomerOrder other = order(OrderRules.CONFIRMATION_PENDING, NOW);
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(account, "one"))
        .thenReturn(List.of(paid, other));
    cancellation.byCustomer(paid);
    verify(refunds).refundCapture(paid, true);
    verify(redemptions, never()).deleteByCustomerIdAndIdempotencyKey(any(), any());

    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(account, "one"))
        .thenReturn(List.of(paid));
    when(paid.getPaymentStatus()).thenReturn("PENDING");
    cancellation.byOthers(paid, "Closed", null);
    verify(refunds, never()).refundCapture(paid, false);
    verify(redemptions).deleteByCustomerIdAndIdempotencyKey(account, "one");
  }

  @Test
  void aStepThatIsNoNewsSendsNoNotice() {
    Notices notices = mock(Notices.class);
    OrderBook book =
        new OrderBook(
            orders,
            mock(CustomerOrderEventRepository.class),
            notices,
            mock(RiderBusy.class),
            clock,
            mock(PharmacyNotice.class));
    book.move(order(OrderRules.RIDER_ASSIGNED, NOW), OrderRules.RIDER_ARRIVED_PHARMACY, null);
    verify(notices, never()).send(any());
  }

  @Test
  void aTripWithoutBothPinsHasNoDistancePay() {
    RiderCash cash = mock(RiderCash.class);
    RiderWorkRatesRepository rates = mock(RiderWorkRatesRepository.class);
    RiderTripService trips =
        new RiderTripService(
            orders,
            shops,
            mock(OrderOfferRepository.class),
            mock(RiderLocationRepository.class),
            rates,
            mock(RiderBusy.class),
            mock(RiderEarnings.class),
            cash,
            mock(OrderRewards.class),
            new DispatchSettings(8, 15, 45, 1, BigDecimal.valueOf(5000)),
            mock(OrderBook.class),
            mock(OrderViews.class),
            mock(OrderParcelPhotoRepository.class),
            mock(PayoutService.class),
            mock(CustomerOrderEventRepository.class),
            clock);
    CustomerOrder order = order(OrderRules.ASSIGNING_RIDER, NOW);
    when(order.getPaymentMethod()).thenReturn("UPI");
    assertThat(trips.cashFull(order, account)).isFalse();

    when(order.getCustomerLongitude()).thenReturn(null);
    int none = trips.earn(order);
    when(order.getCustomerLatitude()).thenReturn(12.97);
    pin(order, null, 77.59);
    assertThat(trips.earn(order)).isEqualTo(none);
    pin(order, 12.97, null);
    assertThat(trips.earn(order)).isEqualTo(none);
    pin(order, 12.97, 77.59);
    assertThat(trips.earn(order)).isEqualTo(none);
    when(order.getCustomerLatitude()).thenReturn(null);
    assertThat(trips.earn(order)).isEqualTo(none);
  }

  private void pin(CustomerOrder order, Double latitude, Double longitude) {
    CustomerOrderPharmacy shop = mock(CustomerOrderPharmacy.class);
    when(shop.getLatitude()).thenReturn(latitude);
    when(shop.getLongitude()).thenReturn(longitude);
    UUID id = order.getId();
    when(shops.findByOrderIdOrderByPharmacyIdAsc(id)).thenReturn(List.of(shop));
  }

  private CustomerOrder order(String status, Instant updated) {
    CustomerOrder row = mock(CustomerOrder.class);
    UUID id = UUID.randomUUID();
    when(row.getId()).thenReturn(id);
    when(row.getAccountId()).thenReturn(account);
    when(row.getStatus()).thenReturn(status);
    when(row.getUpdatedAt()).thenReturn(updated);
    when(orders.lock(id)).thenReturn(Optional.of(row));
    return row;
  }
}
