package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.notifications.PharmacyNotice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderOffer;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.RiderRideOffer;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderWorkRates;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderOfferRepository;
import in.medmate.pharmacy.persistence.orders.RiderRideOfferRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class OfferDispatchTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final UUID orderId = UUID.fromString("00000000-0000-4000-8000-000000000010");
  private final UUID accountId = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private final UUID riderId = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
  private final UUID pharmacyId = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private final OrderOfferRepository offers = mock(OrderOfferRepository.class);
  private final RiderRideOfferRepository rides = mock(RiderRideOfferRepository.class);
  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
  private final RiderProfileRepository profiles = mock(RiderProfileRepository.class);
  private final RiderLocationRepository locations = mock(RiderLocationRepository.class);
  private final RiderBusy duty = mock(RiderBusy.class);
  private final Notices notices = mock(Notices.class);
  private final PharmacyNotice pharmacy = mock(PharmacyNotice.class);
  private final RiderTripService trips = mock(RiderTripService.class);
  private final OrderViews views = mock(OrderViews.class);
  private final OfferDispatch dispatch =
      new OfferDispatch(
          offers,
          rides,
          orders,
          shops,
          profiles,
          locations,
          duty,
          notices,
          pharmacy,
          trips,
          views,
          new DispatchSettings(8, 15, 45, 1, BigDecimal.valueOf(5000)),
          new TransactionTemplate(mock(PlatformTransactionManager.class)),
          clock);

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void wavesNotifyGraceAndCloseAFinishedOrder() {
    OrderOffer missing = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    due(missing);
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    dispatch.run(NOW);
    assertThat(missing.getClosedAt()).isEqualTo(NOW);

    CustomerOrder order = order();
    OrderOffer near = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    OrderOffer grace = OrderOffer.open(orderId, OrderRules.GRACE, BigDecimal.ONE, NOW);
    due(near, grace);
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    orderId,
                    pharmacyId,
                    "Shop",
                    12.97,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    RiderProfile nearRider = RiderProfile.open(riderId, NOW);
    RiderProfile alsoNear = RiderProfile.open(UUID.randomUUID(), NOW);
    RiderProfile far = RiderProfile.open(UUID.randomUUID(), NOW);
    RiderProfile busy = RiderProfile.open(UUID.randomUUID(), NOW);
    RiderProfile denied = RiderProfile.open(UUID.randomUUID(), NOW);
    RiderProfile offered = RiderProfile.open(UUID.randomUUID(), NOW);
    RiderProfile lost = RiderProfile.open(UUID.randomUUID(), NOW);
    when(profiles.findByOnlineTrue())
        .thenReturn(List.of(nearRider, alsoNear, far, busy, denied, offered, lost));
    when(duty.busy(any())).thenReturn(false);
    when(duty.busy(busy.getAccountId())).thenReturn(true);
    when(rides.existsByRiderIdAndStatusAndDeniedAtAfter(any(), any(), any())).thenReturn(false);
    when(rides.existsByRiderIdAndStatusAndDeniedAtAfter(
            denied.getAccountId(), "DENIED", NOW.minusSeconds(300)))
        .thenReturn(true);
    when(rides.findByRiderIdAndOrderId(any(), any())).thenReturn(Optional.empty());
    when(rides.findByRiderIdAndOrderId(offered.getAccountId(), orderId))
        .thenReturn(
            Optional.of(
                RiderRideOffer.open(offered.getAccountId(), orderId, 1, 1, NOW.plusSeconds(9))));
    when(locations.findById(nearRider.getAccountId()))
        .thenReturn(
            Optional.of(
                RiderLocation.open(
                    nearRider.getAccountId(),
                    new RiderRules.Fix(12.97, 77.59, null, null, null),
                    NOW)));
    when(locations.findById(alsoNear.getAccountId()))
        .thenReturn(
            Optional.of(
                RiderLocation.open(
                    alsoNear.getAccountId(),
                    new RiderRules.Fix(12.97, 77.59, null, null, null),
                    NOW)));
    when(locations.findById(far.getAccountId()))
        .thenReturn(
            Optional.of(
                RiderLocation.open(
                    far.getAccountId(), new RiderRules.Fix(20, 80, null, null, null), NOW)));
    when(locations.findById(lost.getAccountId())).thenReturn(Optional.empty());
    RiderWorkRates rate = RiderWorkRates.open(NOW);
    rate.replace(10, null, NOW);
    dispatch.run(NOW);
    verify(notices, org.mockito.Mockito.atLeastOnce()).send(any());
    verify(pharmacy).stillLooking(order);
    assertThat(near.getWave()).isEqualTo(OrderRules.WIDE);
    assertThat(near.getRadiusKm()).isNotNull();
    assertThat(near.getNextWaveAt()).isAfter(NOW);

    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of());
    OrderOffer noPin = OrderOffer.open(orderId, OrderRules.WIDE, BigDecimal.ONE, NOW);
    due(noPin);
    dispatch.run(NOW);
    assertThat(noPin.getWave()).isEqualTo(OrderRules.GRACE);
    order.setStatus(OrderRules.DELIVERED);
    OrderOffer closed = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    due(closed);
    dispatch.run(NOW);
    assertThat(closed.getClosedAt()).isEqualTo(NOW);
    CustomerOrderPharmacy noLongitude =
        CustomerOrderPharmacy.open(
            orderId,
            pharmacyId,
            "Shop",
            12.9,
            null,
            BigDecimal.TEN,
            BigDecimal.ZERO,
            BigDecimal.ONE,
            BigDecimal.ZERO,
            0,
            BigDecimal.TEN);
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(noLongitude));
    OrderOffer wide = OrderOffer.open(orderId, OrderRules.WIDE, BigDecimal.ONE, NOW);
    due(wide);
    dispatch.run(NOW);
    CustomerOrderPharmacy noLatitude =
        CustomerOrderPharmacy.open(
            orderId,
            pharmacyId,
            "Shop",
            null,
            77.59,
            BigDecimal.TEN,
            BigDecimal.ZERO,
            BigDecimal.ONE,
            BigDecimal.ZERO,
            0,
            BigDecimal.TEN);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(noLatitude));
    OrderOffer unpinned = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    due(unpinned);
    dispatch.run(NOW);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    orderId,
                    pharmacyId,
                    "Shop",
                    12.97,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    OrderOffer unrated = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    due(unrated);
    dispatch.run(NOW);
    CurrentPrincipal.set(
        new Principal(riderId, AccountKind.RIDER, null, true, false, null, List.of(), List.of()));
    assertThatThrownBy(dispatch::poll).isInstanceOf(ApiException.class);
  }

  @Test
  void pollApproveAndDeny() {
    CurrentPrincipal.set(new Principal(riderId, AccountKind.RIDER, null));
    RiderRideOffer expired = RiderRideOffer.open(riderId, orderId, 2, 10, NOW.minusSeconds(1));
    RiderRideOffer close =
        RiderRideOffer.open(riderId, UUID.randomUUID(), 1, 12, NOW.plusSeconds(30));
    RiderRideOffer farther =
        RiderRideOffer.open(riderId, UUID.randomUUID(), 4, 8, NOW.plusSeconds(30));
    RiderRideOffer widest =
        RiderRideOffer.open(riderId, UUID.randomUUID(), 9, 1, NOW.plusSeconds(30));
    when(rides.findByRiderIdAndStatus(riderId, "OFFERED"))
        .thenReturn(List.of(expired, farther, close, widest));
    assertThat(dispatch.poll().offer().orderId()).isEqualTo(close.getOrderId());
    assertThat(expired.getStatus()).isEqualTo("EXPIRED");
    when(rides.findByRiderIdAndStatus(riderId, "OFFERED")).thenReturn(List.of());
    assertThat(dispatch.poll().offer()).isNull();

    when(rides.findByRiderIdAndOrderId(riderId, close.getOrderId())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> dispatch.approve(close.getOrderId())).isInstanceOf(ApiException.class);
    when(rides.findByRiderIdAndOrderId(riderId, close.getOrderId())).thenReturn(Optional.of(close));
    CustomerOrder order = order();
    when(orders.lock(close.getOrderId())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> dispatch.approve(close.getOrderId())).isInstanceOf(ApiException.class);
    when(orders.lock(close.getOrderId())).thenReturn(Optional.of(order));
    dispatch.approve(close.getOrderId());
    verify(trips).assign(order, riderId, 12);
    close.deny(NOW);
    assertThatThrownBy(() -> dispatch.approve(close.getOrderId())).isInstanceOf(ApiException.class);
    RiderRideOffer fresh = RiderRideOffer.open(riderId, orderId, 1, 1, NOW.minusSeconds(1));
    when(rides.findByRiderIdAndOrderId(riderId, orderId)).thenReturn(Optional.of(fresh));
    assertThatThrownBy(() -> dispatch.approve(orderId)).isInstanceOf(ApiException.class);
    fresh = RiderRideOffer.open(riderId, orderId, 1, 1, NOW.plusSeconds(10));
    when(rides.findByRiderIdAndOrderId(riderId, orderId)).thenReturn(Optional.of(fresh));
    dispatch.deny(orderId);
    assertThat(fresh.getStatus()).isEqualTo("DENIED");
    assertThat(fresh.getRiderId()).isEqualTo(riderId);
    assertThat(fresh.getDeniedAt()).isEqualTo(NOW);
    assertThatThrownBy(() -> dispatch.deny(orderId)).isInstanceOf(ApiException.class);
    when(rides.findByRiderIdAndOrderId(riderId, orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> dispatch.deny(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(dispatch::poll).isInstanceOf(ApiException.class);
    CurrentPrincipal.clear();
    assertThatThrownBy(dispatch::poll).isInstanceOf(ApiException.class);
  }

  @Test
  void aRiderWithTooMuchCashIsNotAsked() {
    CustomerOrder order = order();
    OrderOffer near = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    due(near);
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    orderId,
                    pharmacyId,
                    "Shop",
                    12.97,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    when(profiles.findByOnlineTrue()).thenReturn(List.of(RiderProfile.open(riderId, NOW)));
    when(trips.cashFull(order, riderId)).thenReturn(true);
    dispatch.run(NOW);
    verify(rides, org.mockito.Mockito.never()).save(any());
    verify(locations, org.mockito.Mockito.never()).findById(riderId);
  }

  /** Each offer gets its own transaction, so it is read again by id. */
  private void due(OrderOffer... rows) {
    when(offers.dueIds(NOW)).thenReturn(java.util.Collections.nCopies(rows.length, orderId));
    var stub = when(offers.findById(orderId));
    for (OrderOffer row : rows) {
      stub = stub.thenReturn(Optional.of(row));
    }
  }

  @Test
  void aRiderWhoMissedAnOfferIsAskedAgainOnTheSameOffer() {
    CustomerOrder order = order();
    due(OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW));
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    orderId,
                    pharmacyId,
                    "Shop",
                    12.97,
                    77.59,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    when(profiles.findByOnlineTrue()).thenReturn(List.of(RiderProfile.open(riderId, NOW)));
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                RiderLocation.open(
                    riderId, new RiderRules.Fix(12.97, 77.59, null, null, null), NOW)));
    when(trips.earn(order)).thenReturn(30);
    RiderRideOffer missed = RiderRideOffer.open(riderId, orderId, 3, 20, NOW.minusSeconds(1));
    when(rides.findByRiderIdAndOrderId(riderId, orderId)).thenReturn(Optional.of(missed));

    dispatch.run(NOW);

    assertThat(missed.missed(NOW)).isFalse();
    assertThat(missed.getEarnRupees()).isEqualTo(30);
    assertThat(missed.getExpiresAt()).isEqualTo(NOW.plusSeconds(45));
    // A second row for the same rider and order would break the unique key.
    verify(rides, never()).save(any());
    verify(notices).send(any());
  }

  @Test
  void oneBrokenOrderDoesNotStopTheOthers() {
    UUID broken = UUID.randomUUID();
    OrderOffer fine = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    when(offers.dueIds(NOW)).thenReturn(List.of(broken, orderId));
    when(offers.findById(broken)).thenThrow(new IllegalStateException("broken"));
    when(offers.findById(orderId)).thenReturn(Optional.of(fine));
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    dispatch.run(NOW);
    assertThat(fine.getClosedAt()).isEqualTo(NOW);
  }

  @Test
  void onlyAMissedOfferIsMadeAgain() {
    RiderRideOffer offer = RiderRideOffer.open(riderId, orderId, 2, 10, NOW.plusSeconds(5));
    assertThat(offer.missed(NOW)).isFalse();
    assertThat(offer.missed(NOW.plusSeconds(5))).isTrue();
    offer.offerAgain(3, 12, NOW.plusSeconds(60));
    assertThat(offer.missed(NOW.plusSeconds(5))).isFalse();
    assertThat(offer.getEarnRupees()).isEqualTo(12);
    offer.expire();
    assertThat(offer.missed(NOW)).isTrue();
    offer.deny(NOW);
    assertThat(offer.missed(NOW.plusSeconds(90))).isFalse();
  }

  @Test
  void openingAgainRestartsAClosedSearch() {
    OrderOffer closed = OrderOffer.open(orderId, OrderRules.GRACE, BigDecimal.ONE, NOW);
    closed.close(NOW);
    when(offers.findById(orderId)).thenReturn(Optional.of(closed));
    dispatch.open(orderId);
    assertThat(closed.getClosedAt()).isNull();
    assertThat(closed.getWave()).isEqualTo(OrderRules.NEAR);
    verify(rides).deleteByOrderId(orderId);
  }

  private CustomerOrder order() {
    return CustomerOrder.open(
        orderId,
        accountId,
        "key",
        null,
        "COD",
        "STANDARD",
        null,
        null,
        OrderRules.ASSIGNING_RIDER,
        OrderRules.PENDING,
        BigDecimal.TEN,
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ONE,
        BigDecimal.ZERO.setScale(2),
        new BigDecimal("11.00"),
        0,
        "Asha",
        "9800011122",
        12.97,
        77.59,
        "1234",
        NOW);
  }
}
