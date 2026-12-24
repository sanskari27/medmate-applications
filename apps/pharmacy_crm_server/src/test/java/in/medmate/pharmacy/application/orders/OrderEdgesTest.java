package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.application.prescriptions.PrescriptionFiles;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.application.riders.ports.RiderEarnings;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderOffer;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderOfferRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderWorkRatesRepository;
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
import org.springframework.dao.DataIntegrityViolationException;

class OrderEdgesTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final UUID orderId = UUID.fromString("00000000-0000-4000-8000-000000000010");
  private final UUID accountId = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private final UUID riderId = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
  private final UUID pharmacyId = UUID.fromString("00000000-0000-4000-8000-000000000001");

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void pharmacyAndCustomerEdges() throws Exception {
    CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
    CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
    CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
    PharmacyRepository pharmacies = mock(PharmacyRepository.class);
    OrderRelease release = mock(OrderRelease.class);
    OrderCancellation cancellation = mock(OrderCancellation.class);
    OrderViews views = mock(OrderViews.class);
    PharmacyOrderService pharmacy =
        new PharmacyOrderService(
            orders,
            lines,
            shops,
            pharmacies,
            mock(PrescriptionUploadRepository.class),
            mock(PrescriptionFiles.class),
            release,
            mock(BillingService.class),
            mock(ShelfMoves.class),
            mock(OrderBook.class),
            cancellation,
            views,
            mock(OfferDispatch.class),
            clock);
    CurrentPrincipal.set(owner());
    CustomerOrder waiting = order(OrderRules.PRESCRIPTION_PENDING);
    CustomerOrderPharmacy mine = shop(pharmacyId);
    CustomerOrderPharmacy other = shop(UUID.randomUUID());
    when(orders.forPharmacy(any(), any())).thenReturn(List.of());
    when(views.showAll(any(), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(List.of());
    pharmacy.list();
    verify(release).ofPharmacy(pharmacyId);
    when(orders.lock(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"accept\"}")))
        .isInstanceOf(ApiException.class);
    when(orders.lock(orderId)).thenReturn(Optional.of(waiting));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(other));
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"accept\"}")))
        .isInstanceOf(ApiException.class);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(mine));
    waiting.setStatus(OrderRules.DELIVERED);
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"accept\"}")))
        .isInstanceOf(ApiException.class);
    waiting.setStatus(OrderRules.CONFIRMATION_PENDING);
    when(lines.findByOrderIdOrderByIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    orderId,
                    UUID.randomUUID(),
                    "P",
                    "P",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    false)));
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"accept\"}")))
        .hasMessage(OrderRules.MISSING);
    when(pharmacies.lockById(pharmacyId))
        .thenReturn(Optional.of(new Pharmacy(pharmacyId, accountId, NOW)));
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"accept\"}")))
        .hasMessage(OrderRules.EMPTY);
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    when(views.show(any(CustomerOrder.class), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(null);
    assertThatThrownBy(() -> pharmacy.get(orderId)).isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.of(waiting));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(other));
    assertThatThrownBy(() -> pharmacy.get(orderId)).isInstanceOf(ApiException.class);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(mine));
    waiting.setStatus(OrderRules.CONFIRMATION_PENDING);
    waiting.setPaymentStatus(OrderRules.PENDING);
    when(orders.lock(orderId)).thenReturn(Optional.of(waiting));
    pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"reject\",\"reason\":\"closed\"}"));
    assertThatThrownBy(() -> pharmacy.decide(orderId, null)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("[]")))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("{}")))
        .isInstanceOf(ApiException.class);

    RiderLocationRepository locations = mock(RiderLocationRepository.class);
    CustomerOrderService customers =
        new CustomerOrderService(orders, locations, release, cancellation, views);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    CustomerOrder row = order(OrderRules.CONFIRMATION_PENDING);
    when(orders.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId))
        .thenReturn(List.of(row));
    when(views.showAll(any(), org.mockito.ArgumentMatchers.eq(true))).thenReturn(List.of());
    customers.list();
    when(orders.lock(orderId)).thenReturn(Optional.of(row));
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> customers.cancel(orderId)).isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.of(row));
    assertThatThrownBy(() -> customers.get(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.RIDER, null));
    assertThatThrownBy(customers::list).isInstanceOf(ApiException.class);

    Payments payments = mock(Payments.class);
    PaymentService paymentService =
        new PaymentService(
            payments, mock(WebhookLog.class), mock(PaymentSettlement.class), orders, views, clock);
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null));
    when(orders.lock(orderId)).thenReturn(Optional.of(row));
    when(orders.findById(orderId)).thenReturn(Optional.of(row));
    assertThatThrownBy(() -> paymentService.reopen(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.RIDER, null));
    assertThatThrownBy(() -> paymentService.confirm(orderId)).isInstanceOf(ApiException.class);
  }

  @Test
  void riderEdges() throws Exception {
    CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
    CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
    OrderOfferRepository offers = mock(OrderOfferRepository.class);
    RiderLocationRepository locations = mock(RiderLocationRepository.class);
    RiderBusy duty = mock(RiderBusy.class);
    OrderBook book = mock(OrderBook.class);
    OrderViews views = mock(OrderViews.class);
    RiderCash cash = mock(RiderCash.class);
    when(cash.sums(any())).thenReturn(new RiderCash.Sums(BigDecimal.ZERO, BigDecimal.ZERO));
    RiderTripService trips =
        new RiderTripService(
            orders,
            shops,
            offers,
            locations,
            mock(RiderWorkRatesRepository.class),
            duty,
            mock(RiderEarnings.class),
            cash,
            mock(OrderRewards.class),
            new DispatchSettings(8, 15, 45, 8, BigDecimal.valueOf(5000)),
            book,
            views,
            mock(in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository.class),
            mock(PayoutService.class),
            mock(in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository.class),
            clock);
    CurrentPrincipal.set(new Principal(riderId, AccountKind.RIDER, null));
    CustomerOrder order = order(OrderRules.RIDER_ARRIVED_CUSTOMER);
    order.setRiderAccountId(riderId);
    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    when(views.show(any(CustomerOrder.class), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(null);
    assertThatThrownBy(() -> trips.deliveryOtp(orderId, JSON.readTree("{\"otp\":\"0000\"}")))
        .hasMessage(OrderRules.OTP_WRONG);
    assertThat(order.getDeliveryOtpAttempts()).isEqualTo(1);
    assertThatThrownBy(() -> trips.deliveryOtp(orderId, null)).hasMessage(OrderRules.OTP_WRONG);
    order.setDeliveryOtpMatched(true);
    trips.deliveryOtp(orderId, null);
    order.setPaymentMethod("CARD");
    assertThatThrownBy(() -> trips.payment(orderId, null)).isInstanceOf(ApiException.class);
    order.setPaymentMethod("COD");
    order.setDeliveryOtpMatched(false);
    assertThatThrownBy(() -> trips.deliver(orderId)).hasMessage(OrderRules.OTP_WRONG);
    order.setDeliveryOtpMatched(true);
    order.setPaymentStatus(OrderRules.PENDING);
    assertThatThrownBy(() -> trips.deliver(orderId)).hasMessage(OrderRules.UNPAID);
    // 13 rule 3: cash in hand and missing cash count together.
    when(cash.sums(riderId))
        .thenReturn(new RiderCash.Sums(BigDecimal.valueOf(990), BigDecimal.valueOf(4000)));
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(null);
    assertThatThrownBy(() -> trips.assign(order, riderId, 1)).hasMessage(OrderRules.CASH);
    when(cash.sums(riderId)).thenReturn(new RiderCash.Sums(BigDecimal.ZERO, BigDecimal.ZERO));
    order.setRiderAccountId(riderId);
    order.setStatus(OrderRules.RIDER_ASSIGNED);
    assertThatThrownBy(() -> trips.payment(orderId, JSON.readTree("{\"amount\":\"11.00\"}")))
        .hasMessage(OrderRules.STEP);
    order.setStatus(OrderRules.DELIVERED);
    assertThatThrownBy(() -> trips.assign(order, riderId, 1)).hasMessage(OrderRules.STEP);
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(null);
    when(duty.busy(riderId)).thenReturn(true);
    assertThatThrownBy(() -> trips.assign(order, riderId, 1)).hasMessage(OrderRules.BUSY);
    when(duty.busy(riderId)).thenReturn(false);
    when(orders.existsByRiderAccountIdAndStatusIn(any(), any())).thenReturn(false);
    org.mockito.Mockito.doThrow(new DataIntegrityViolationException("one"))
        .when(orders)
        .saveAndFlush(any());
    assertThatThrownBy(() -> trips.assign(order, riderId, 0)).hasMessage(OrderRules.BUSY);
    org.mockito.Mockito.doAnswer(invocation -> invocation.getArgument(0))
        .when(orders)
        .saveAndFlush(any());
    order.setRiderAccountId(null);
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    OrderOffer offer = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    when(offers.findById(orderId)).thenReturn(Optional.of(offer));
    trips.assign(order, riderId, 0);
    verify(offers).save(offer);
    order.setStatus(OrderRules.RIDER_ASSIGNED);
    when(locations.findById(riderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> trips.arrivedPharmacy(orderId)).hasMessage(OrderRules.STALE);
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                in.medmate.pharmacy.domain.riders.RiderLocation.open(
                    riderId, new RiderRules.Fix(1, 2, null, null, null), NOW)));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(shop(pharmacyId)));
    assertThatThrownBy(() -> trips.arrivedPharmacy(orderId)).hasMessage(OrderRules.FAR);
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.RIDER, null));
    assertThatThrownBy(() -> trips.get(orderId)).isInstanceOf(ApiException.class);
    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    assertThatThrownBy(() -> trips.onTheWay(orderId)).isInstanceOf(ApiException.class);
    when(orders.findByStatus(OrderRules.ASSIGNING_RIDER))
        .thenReturn(List.of(order(OrderRules.ASSIGNING_RIDER)));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of());
    trips.list();
    CurrentPrincipal.set(
        new Principal(riderId, AccountKind.RIDER, null, true, false, null, List.of(), List.of()));
    assertThatThrownBy(trips::list).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(riderId, AccountKind.RIDER, null));
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(riderId);
    assertThatThrownBy(() -> trips.assign(order, riderId, 1)).hasMessage(OrderRules.STEP);
    order.setRiderAccountId(null);
    when(duty.busy(riderId)).thenReturn(false);
    when(orders.existsByRiderAccountIdAndStatusIn(any(), any())).thenReturn(true);
    assertThatThrownBy(() -> trips.assign(order, riderId, 1)).hasMessage(OrderRules.BUSY);
    when(orders.existsByRiderAccountIdAndStatusIn(any(), any())).thenReturn(false);
    when(offers.findById(orderId)).thenReturn(Optional.empty());
    org.mockito.Mockito.doAnswer(invocation -> invocation.getArgument(0))
        .when(orders)
        .saveAndFlush(any());
    trips.assign(order, riderId, 0);
    order.setRiderAccountId(null);
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    OrderOffer closedOffer = OrderOffer.open(orderId, OrderRules.NEAR, BigDecimal.ONE, NOW);
    closedOffer.close(NOW);
    when(offers.findById(orderId)).thenReturn(Optional.of(closedOffer));
    trips.assign(order, riderId, 0);
    order.setStatus(OrderRules.RIDER_ASSIGNED);
    order.setRiderAccountId(riderId);
    order.setDeliveryOtpAttempts(5);
    order.setDeliveryOtpMatched(false);
    assertThatThrownBy(() -> trips.deliveryOtp(orderId, JSON.readTree("1")))
        .hasMessage(OrderRules.OTP_LOCKED);
    assertThatThrownBy(() -> trips.deliveryOtp(orderId, JSON.readTree("{\"otp\":1}")))
        .hasMessage(OrderRules.OTP_LOCKED);
    assertThatThrownBy(() -> trips.deliveryOtp(orderId, JSON.readTree("{}")))
        .hasMessage(OrderRules.OTP_LOCKED);
    order.setPaymentStatus(OrderRules.PAID);
    order.setDeliveryOtpMatched(true);
    order.setRiderEarnRupees(null);
    order.setStatus(OrderRules.RIDER_ARRIVED_CUSTOMER);
    trips.payment(orderId, null);
    trips.deliver(orderId);
    order.setStatus(OrderRules.RIDER_ARRIVED_CUSTOMER);
    order.setRiderEarnRupees(0);
    trips.deliver(orderId);
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                in.medmate.pharmacy.domain.riders.RiderLocation.open(
                    riderId, new RiderRules.Fix(1, 2, null, null, null), NOW.minusSeconds(40))));
    order.setStatus(OrderRules.RIDER_ASSIGNED);
    assertThatThrownBy(() -> trips.arrivedPharmacy(orderId)).hasMessage(OrderRules.STALE);
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                in.medmate.pharmacy.domain.riders.RiderLocation.open(
                    riderId, new RiderRules.Fix(12.9, 77.5, null, null, null), NOW)));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of());
    assertThatThrownBy(() -> trips.arrivedPharmacy(orderId)).hasMessage(OrderRules.FAR);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    orderId,
                    pharmacyId,
                    "Shop",
                    null,
                    77.5,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ZERO,
                    0,
                    BigDecimal.TEN)));
    assertThatThrownBy(() -> trips.arrivedPharmacy(orderId)).hasMessage(OrderRules.FAR);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(pin(12.9, null)));
    assertThatThrownBy(() -> trips.arrivedPharmacy(orderId)).hasMessage(OrderRules.FAR);
    CustomerOrder plain = order(OrderRules.CONFIRMATION_PENDING);
    when(orders.findById(orderId)).thenReturn(Optional.of(order), Optional.of(plain));
    when(orders.findByStatus(any())).thenReturn(List.of(order));
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                in.medmate.pharmacy.domain.riders.RiderLocation.open(
                    riderId, new RiderRules.Fix(40, 40, null, null, null), NOW)));
    trips.list();
    CustomerOrderService customers =
        new CustomerOrderService(
            orders, locations, mock(OrderRelease.class), mock(OrderCancellation.class), views);
    when(views.track(any(), any(), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(null);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    when(orders.findById(orderId)).thenReturn(Optional.of(plain));
    when(orders.lock(orderId)).thenReturn(Optional.of(plain));
    customers.track(orderId);
    customers.cancel(orderId);
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> customers.track(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(
        new Principal(riderId, AccountKind.RIDER, null, true, false, null, List.of(), List.of()));
    order.setRiderAccountId(riderId);
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    assertThatThrownBy(() -> customers.track(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(riderId, AccountKind.RIDER, null));
    plain.setRiderAccountId(null);
    when(orders.findById(orderId)).thenReturn(Optional.of(plain));
    assertThatThrownBy(() -> customers.track(orderId)).isInstanceOf(ApiException.class);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(shop(pharmacyId)));
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(null);
    order.setCustomerLatitude(null);
    when(duty.busy(riderId)).thenReturn(false);
    when(orders.existsByRiderAccountIdAndStatusIn(any(), any())).thenReturn(false);
    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(null);
    order.setCustomerLatitude(12.9);
    order.setCustomerLongitude(null);
    when(orders.findById(orderId)).thenReturn(Optional.of(order));
    trips.get(orderId);
    CustomerOrder parked = order(OrderRules.CONFIRMATION_PENDING);
    when(orders.findById(orderId)).thenReturn(Optional.of(parked));
    assertThatThrownBy(() -> trips.get(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(trips::list).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(riderId, AccountKind.RIDER, null));
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(null);
    when(orders.findByStatus(any())).thenReturn(List.of(order));
    when(locations.findById(riderId)).thenReturn(Optional.empty());
    trips.list();
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                in.medmate.pharmacy.domain.riders.RiderLocation.open(
                    riderId, new RiderRules.Fix(12.9, 77.5, null, null, null), NOW)));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of());
    trips.list();
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(pin(null, 77.5)));
    trips.list();
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(pin(12.9, null)));
    trips.list();
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(shop(pharmacyId)));
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                in.medmate.pharmacy.domain.riders.RiderLocation.open(
                    riderId, new RiderRules.Fix(40, 40, null, null, null), NOW)));
    trips.list();
    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of());
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(null);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(pin(null, 77.5)));
    order.setStatus(OrderRules.ASSIGNING_RIDER);
    order.setRiderAccountId(null);
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(pin(12.9, null)));
  }

  private CustomerOrder order(String status) {
    return CustomerOrder.open(
        orderId,
        accountId,
        "key",
        null,
        "COD",
        "STANDARD",
        null,
        null,
        status,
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

  private CustomerOrderPharmacy pin(Double latitude, Double longitude) {
    return CustomerOrderPharmacy.open(
        orderId,
        pharmacyId,
        "Shop",
        latitude,
        longitude,
        BigDecimal.TEN,
        BigDecimal.ZERO,
        BigDecimal.ONE,
        BigDecimal.ZERO,
        0,
        BigDecimal.TEN);
  }

  private CustomerOrderPharmacy shop(UUID id) {
    return CustomerOrderPharmacy.open(
        orderId,
        id,
        "Shop",
        12.9,
        77.5,
        BigDecimal.TEN,
        BigDecimal.ZERO,
        BigDecimal.ONE,
        BigDecimal.ZERO,
        0,
        BigDecimal.TEN);
  }

  private Principal owner() {
    return new Principal(
        accountId,
        AccountKind.PHARMACY_OWNER,
        pharmacyId,
        false,
        false,
        "approved",
        List.of(),
        List.of());
  }
}
