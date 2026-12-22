package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.application.orders.ports.Payments.Session;
import in.medmate.pharmacy.application.orders.ports.Payments.Verified;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.application.riders.ports.RiderEarnings;
import in.medmate.pharmacy.application.stock.ShelfBatch;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.domain.customer.AddressRules.Draft;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderEvent;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.RiderDuty;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderWorkRates;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CashfreeEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderOfferRepository;
import in.medmate.pharmacy.persistence.orders.RiderDutyRepository;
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

class OrderBehaviorTest {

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
  void smallTypes() {
    new OrderHttp();
    assertThat(OrderHttp.get(() -> "ok")).isEqualTo("ok");
    OrderHttp.check(() -> {});
    assertThatThrownBy(
            () ->
                OrderHttp.get(
                    () -> {
                      throw new OrderRules.Invalid("bad");
                    }))
        .hasMessage("bad");
    assertThatThrownBy(
            () ->
                OrderHttp.check(
                    () -> {
                      throw new OrderRules.Invalid("bad");
                    }))
        .hasMessage("bad");
    DispatchSettings settings = new DispatchSettings(8, 15, 45, 8);
    assertThat(settings.radius(OrderRules.NEAR)).isEqualTo(8);
    assertThat(settings.radius(OrderRules.WIDE)).isEqualTo(15);
    assertThat(settings.wideKm()).isEqualTo(15);
    assertThat(settings.offerSeconds()).isEqualTo(45);
    assertThat(settings.limit()).isEqualTo(8);
    OfferSweep sweep = new OfferSweep(mock(OfferDispatch.class), clock);
    sweep.sweep();
    RiderDutyRepository duties = mock(RiderDutyRepository.class);
    OrderDuty duty = new OrderDuty(duties);
    when(duties.findById(riderId)).thenReturn(Optional.empty());
    assertThat(duty.busy(riderId)).isFalse();
    RiderDuty row = RiderDuty.open(riderId);
    when(duties.findById(riderId)).thenReturn(Optional.of(row));
    assertThat(duty.busy(riderId)).isFalse();
    row.setBusy(true);
    assertThat(duty.busy(riderId)).isTrue();
    when(duties.findById(riderId)).thenReturn(Optional.empty(), Optional.of(row));
    duty.setBusy(riderId, true);
    duty.setBusy(riderId, false);
    verify(duties, org.mockito.Mockito.atLeastOnce()).save(any());
  }

  @Test
  void bookRewardsOtpAndViews() {
    CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
    CustomerOrderEventRepository events = mock(CustomerOrderEventRepository.class);
    Notices notices = mock(Notices.class);
    RiderBusy duty = mock(RiderBusy.class);
    OrderBook book = new OrderBook(orders, events, notices, duty, clock);
    CustomerOrder order = order(OrderRules.RIDER_ASSIGNED);
    order.setRiderAccountId(riderId);
    book.move(order, OrderRules.RIDER_ASSIGNED, null);
    book.move(order, OrderRules.DELIVERED, "done");
    verify(duty).setBusy(riderId, false);
    CustomerOrder plain = order(OrderRules.CONFIRMATION_PENDING);
    book.move(plain, OrderRules.CANCELLED, null);
    CustomerWallet wallet = mock(CustomerWallet.class);
    OrderRewards rewards =
        new OrderRewards(
            orders, wallet, clock, mock(org.springframework.beans.factory.ObjectProvider.class));
    when(orders.lock(orderId)).thenReturn(Optional.empty(), Optional.of(plain), Optional.of(plain));
    plain.setRewardGranted(true);
    rewards.grant(List.of(orderId, orderId, orderId));
    plain.setRewardGranted(false);
    when(orders.lock(orderId)).thenReturn(Optional.of(plain));
    rewards.grant(List.of(orderId));
    verify(wallet).credit(accountId, "order", 15);
    rewards.schedule(List.of(orderId));
    OtpFailures failures = new OtpFailures(orders);
    when(orders.lock(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> failures.bump(orderId)).isInstanceOf(ApiException.class);
    when(orders.lock(orderId)).thenReturn(Optional.of(plain));
    assertThat(failures.bump(orderId)).isEqualTo(1);
    CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
    CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
    DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
    when(lines.findByOrderIdOrderByIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    orderId,
                    pharmacyId,
                    "P1",
                    "Crocin",
                    null,
                    1,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    false)));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderPharmacy.open(
                    orderId,
                    pharmacyId,
                    "Shop",
                    12.9,
                    77.5,
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    0,
                    BigDecimal.TEN)));
    when(events.findByOrderIdOrderByOccurredAtAscIdAsc(orderId))
        .thenReturn(
            List.of(CustomerOrderEvent.open(orderId, OrderRules.CONFIRMATION_PENDING, NOW)));
    DeliveryAddress address =
        DeliveryAddress.create(
            accountId,
            new Draft(
                "Home",
                "Street",
                null,
                null,
                "Bengaluru",
                "560001",
                12.9,
                77.5,
                "Asha",
                "9800011122",
                false,
                false,
                false,
                false,
                true,
                null),
            NOW);
    CustomerOrder withAddress = order(OrderRules.PAYMENT_PENDING);
    withAddress.setPaymentSessionId("sess");
    withAddress.setCashfreeOrderId("cf");
    var field = addressId(withAddress, address.getId());
    when(addresses.findById(address.getId())).thenReturn(Optional.of(address), Optional.empty());
    CustomerOrderRepository listed = mock(CustomerOrderRepository.class);
    when(listed.findByAccountIdAndCheckoutKeyOrderByIdAsc(any(), any())).thenReturn(List.of());
    AccountRepository accounts = mock(AccountRepository.class);
    PharmacyRepository pharmacies = mock(PharmacyRepository.class);
    WalletAccountRepository wallets = mock(WalletAccountRepository.class);
    PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
    when(accounts.findById(any())).thenReturn(Optional.empty());
    when(pharmacies.findById(any())).thenReturn(Optional.empty());
    when(wallets.findById(any())).thenReturn(Optional.empty());
    when(uploads.findById(any())).thenReturn(Optional.empty());
    OrderViews renderer =
        new OrderViews(
            listed, lines, shops, events, addresses, accounts, pharmacies, wallets, uploads);
    assertThat(renderer.showAll(List.of(field), true).get(0).payment().sessionId())
        .isEqualTo("sess");
    assertThat(renderer.show(field, false).address()).isNull();
    assertThat(renderer.show(order(OrderRules.CONFIRMATION_PENDING), true).payment()).isNull();
    RiderLocation fix =
        RiderLocation.open(riderId, new RiderRules.Fix(12.9, 77.5, null, null, null), NOW);
    assertThat(renderer.track(field, fix, true).rider().latitude()).isEqualTo(12.9);
    assertThat(renderer.track(field, null, false).rider()).isNull();
    withAddress.setStatus(OrderRules.CONFIRMATION_PENDING);
    assertThat(renderer.show(withAddress, true).payment().sessionId()).isNull();
  }

  @Test
  void paymentAndCustomer() throws Exception {
    Payments payments = mock(Payments.class);
    WebhookLog log = new WebhookLog(mock(CashfreeEventRepository.class), clock);
    CashfreeEventRepository events = mock(CashfreeEventRepository.class);
    log = new WebhookLog(events, clock);
    when(events.findByDigest("d"))
        .thenReturn(
            Optional.empty(),
            Optional.of(mock(in.medmate.pharmacy.domain.orders.CashfreeEvent.class)));
    log.keep(new Verified(true, orderId, BigDecimal.TEN, OrderRules.PAID, "d"));
    log.keep(new Verified(true, orderId, BigDecimal.TEN, OrderRules.PAID, "d"));
    PaymentSettlement settlement = mock(PaymentSettlement.class);
    CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
    OrderViews views = mock(OrderViews.class);
    PaymentService paymentsService =
        new PaymentService(payments, log, settlement, orders, views, clock);
    when(payments.verify(any(), any(), any())).thenReturn(Verified.rejected());
    assertThatThrownBy(() -> paymentsService.ingest("t", new byte[0], "s"))
        .isInstanceOf(ApiException.class);
    when(payments.verify(any(), any(), any()))
        .thenReturn(new Verified(true, orderId, BigDecimal.TEN, OrderRules.PAID, "d"));
    paymentsService.ingest("t", new byte[0], "s");
    verify(settlement).apply(orderId, BigDecimal.TEN, OrderRules.PAID);
    when(payments.returnTarget("1")).thenReturn("app://pay?order_id=1");
    assertThat(paymentsService.returnTarget("1")).contains("order_id");
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    CustomerOrder row = order(OrderRules.PAYMENT_PENDING);
    when(orders.findById(orderId)).thenReturn(Optional.of(row));
    when(views.show(row, true)).thenReturn(null);
    assertThat(paymentsService.confirm(orderId)).isNull();
    when(orders.lock(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> paymentsService.reopen(orderId)).isInstanceOf(ApiException.class);
    when(orders.lock(orderId)).thenReturn(Optional.of(row));
    when(payments.open(any())).thenReturn(new Session("cf", "sess"));
    row.setPaymentMethod("CARD");
    paymentsService.reopen(orderId);
    row.setStatus(OrderRules.CONFIRMATION_PENDING);
    assertThatThrownBy(() -> paymentsService.reopen(orderId)).isInstanceOf(ApiException.class);
    row.setStatus(OrderRules.PAYMENT_PENDING);
    row.setPaymentMethod("COD");
    assertThatThrownBy(() -> paymentsService.reopen(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(riderId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> paymentsService.confirm(orderId)).isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> paymentsService.confirm(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> paymentsService.confirm(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.RIDER, null));
    assertThatThrownBy(() -> paymentsService.confirm(orderId)).isInstanceOf(ApiException.class);

    RiderLocationRepository locations = mock(RiderLocationRepository.class);
    PrescriptionStatus prescriptions = mock(PrescriptionStatus.class);
    OrderRefunds refunds = mock(OrderRefunds.class);
    OrderBook book = mock(OrderBook.class);
    CustomerOrderService customers =
        new CustomerOrderService(orders, locations, prescriptions, refunds, book, views);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    CustomerOrder waiting = order(OrderRules.PRESCRIPTION_PENDING);
    when(orders.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId))
        .thenReturn(List.of(waiting));
    when(prescriptions.of(accountId, null)).thenReturn("pending", "approved");
    when(views.showAll(any(), org.mockito.ArgumentMatchers.eq(true))).thenReturn(List.of());
    customers.list();
    customers.list();
    verify(book).move(waiting, OrderRules.CONFIRMATION_PENDING, null);
    when(orders.findById(orderId)).thenReturn(Optional.of(waiting));
    customers.get(orderId);
    when(orders.lock(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> customers.cancel(orderId)).isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> customers.track(orderId)).isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.of(waiting));
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> customers.get(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    when(orders.lock(orderId)).thenReturn(Optional.of(waiting));
    waiting.setStatus(OrderRules.CONFIRMATION_PENDING);
    waiting.setPaymentStatus(OrderRules.PAID);
    customers.cancel(orderId);
    verify(refunds).refundCapture(waiting);
    waiting.setStatus(OrderRules.DELIVERED);
    assertThatThrownBy(() -> customers.cancel(orderId)).isInstanceOf(ApiException.class);
    CustomerOrder tracked = order(OrderRules.RIDER_ASSIGNED);
    tracked.setRiderAccountId(riderId);
    when(orders.findById(orderId)).thenReturn(Optional.of(tracked));
    when(locations.findById(riderId))
        .thenReturn(
            Optional.empty(),
            Optional.of(
                RiderLocation.open(riderId, new RiderRules.Fix(1, 2, null, null, null), NOW)));
    when(views.track(any(), any(), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(null);
    customers.track(orderId);
    CurrentPrincipal.set(new Principal(riderId, AccountKind.RIDER, null));
    customers.track(orderId);
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.RIDER, null));
    assertThatThrownBy(() -> customers.track(orderId)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(
        new Principal(accountId, AccountKind.ADMIN, null, true, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> customers.track(orderId)).isInstanceOf(ApiException.class);
  }

  @Test
  void pharmacyRiderAndOffers() throws Exception {
    CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
    CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
    CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
    OrderOfferRepository offers = mock(OrderOfferRepository.class);
    PrescriptionStatus prescriptions = mock(PrescriptionStatus.class);
    BillingService billing = mock(BillingService.class);
    ShelfMoves shelf = mock(ShelfMoves.class);
    OrderBook book = mock(OrderBook.class);
    OrderRefunds refunds = mock(OrderRefunds.class);
    OrderViews views = mock(OrderViews.class);
    DispatchSettings settings = new DispatchSettings(8, 15, 45, 1);
    PharmacyOrderService pharmacy =
        new PharmacyOrderService(
            orders,
            lines,
            shops,
            offers,
            prescriptions,
            billing,
            shelf,
            book,
            refunds,
            views,
            settings,
            clock);
    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PHARMACY_OWNER,
            pharmacyId,
            false,
            false,
            "approved",
            List.of(),
            List.of()));
    when(orders.findByStatus(OrderRules.PRESCRIPTION_PENDING)).thenReturn(List.of());
    when(orders.forPharmacy(pharmacyId, List.of(OrderRules.CONFIRMATION_PENDING)))
        .thenReturn(List.of());
    when(views.show(any(CustomerOrder.class), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(null);
    when(views.showAll(any(), org.mockito.ArgumentMatchers.eq(false))).thenReturn(List.of());
    when(views.desk(any(), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(OrderViews.OrderList.blank(List.of()));
    pharmacy.list();
    OrderViews.OrderView kept =
        orderView(
            orderId,
            "UPI",
            "PAID",
            "HOME_DELIVERY",
            "40.00",
            true,
            "Bengaluru",
            "560001",
            "Ada",
            "9886012345",
            Instant.parse("2026-12-10T00:00:00Z"));
    OrderViews.OrderView dropped =
        orderView(
            UUID.randomUUID(),
            "COD",
            "PENDING",
            "STANDARD",
            "5.00",
            false,
            "Mysuru",
            "570001",
            "Bea",
            "9000000000",
            Instant.parse("2026-11-01T00:00:00Z"));
    when(orders.forPharmacy(org.mockito.ArgumentMatchers.eq(pharmacyId), any()))
        .thenReturn(List.of());
    when(views.desk(any(), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(OrderViews.OrderList.blank(List.of(kept, dropped)));
    assertThat(
            pharmacy
                .list(
                    "ada",
                    OrderRules.CONFIRMATION_PENDING + ", " + OrderRules.CONFIRMATION_PENDING,
                    "PAID",
                    "UPI",
                    "HOME_DELIVERY",
                    "required",
                    "2026-12-01",
                    "2026-12-31",
                    "10",
                    "80",
                    "560001")
                .orders())
        .containsExactly(kept);
    assertThat(
            pharmacy
                .list(null, " , ", null, null, null, "none", null, null, null, null, "mysuru")
                .orders())
        .containsExactly(dropped);
    assertThat(
            pharmacy
                .list("zzz", null, null, null, null, "any", null, null, null, null, null)
                .orders())
        .isEmpty();
    assertThat(
            pharmacy
                .list(null, null, "PAID", null, null, null, null, null, null, null, null)
                .orders())
        .containsExactly(kept);
    assertThat(
            pharmacy
                .list(null, null, null, "UPI", null, null, null, null, null, null, null)
                .orders())
        .containsExactly(kept);
    assertThat(
            pharmacy
                .list(null, null, null, null, "HOME_DELIVERY", null, null, null, null, null, null)
                .orders())
        .containsExactly(kept);
    assertThat(
            pharmacy
                .list(null, null, null, null, null, null, "2026-12-01", null, null, null, null)
                .orders())
        .containsExactly(kept);
    assertThat(
            pharmacy
                .list(null, null, null, null, null, null, null, "2026-11-15", null, null, null)
                .orders())
        .containsExactly(dropped);
    assertThat(
            pharmacy
                .list(null, null, null, null, null, null, null, null, "20", null, null)
                .orders())
        .containsExactly(kept);
    assertThat(
            pharmacy
                .list(null, null, null, null, null, null, null, null, null, "10", null)
                .orders())
        .containsExactly(dropped);
    assertThat(
            pharmacy
                .list(null, null, null, null, null, null, null, null, null, null, "nope")
                .orders())
        .isEmpty();
    assertThat(pharmacy.list("  ", null, " ", " ", " ", "maybe", " ", " ", " ", " ", " ").orders())
        .hasSize(2);
    assertThat(
            pharmacy
                .list("98860", null, null, null, null, null, null, null, null, null, "Bengaluru")
                .orders())
        .containsExactly(kept);
    OrderViews.OrderView bare =
        new OrderViews.OrderView(
            UUID.randomUUID(),
            OrderRules.CONFIRMATION_PENDING,
            null,
            "UPI",
            "PAID",
            "HOME_DELIVERY",
            null,
            null,
            null,
            "10.00",
            "0.00",
            "0.00",
            "0.00",
            "0.00",
            "40.00",
            0,
            "INR",
            null,
            false,
            null,
            List.of(),
            List.of(),
            null,
            List.of(),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            List.of());
    when(views.desk(any(), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(OrderViews.OrderList.blank(List.of(bare)));
    assertThat(
            pharmacy
                .list(
                    "zzz",
                    null,
                    null,
                    null,
                    null,
                    null,
                    "2026-12-01",
                    "2026-12-31",
                    null,
                    null,
                    "560")
                .orders())
        .isEmpty();
    assertThat(
            pharmacy
                .list(null, null, null, null, null, " ", null, null, null, null, "560")
                .orders())
        .isEmpty();
    assertThat(
            pharmacy
                .list(null, null, null, null, null, null, null, null, null, null, null)
                .orders())
        .containsExactly(bare);
    when(views.desk(any(), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(OrderViews.OrderList.blank(List.of(kept, dropped)));
    assertThat(
            pharmacy
                .list("Ada", " ", null, null, null, "required", null, null, null, null, null)
                .orders())
        .containsExactly(kept);
    assertThat(
            pharmacy
                .list(null, null, null, null, null, "any", null, null, null, null, null)
                .orders())
        .hasSize(2);
    assertThat(
            pharmacy
                .list(
                    kept.id().toString(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null)
                .orders())
        .containsExactly(kept);
    when(views.desk(any(), org.mockito.ArgumentMatchers.eq(false)))
        .thenReturn(OrderViews.OrderList.blank(List.of(dropped)));
    assertThat(
            pharmacy
                .list(null, null, null, null, null, "required", null, null, null, null, null)
                .orders())
        .isEmpty();
    CustomerOrder pending = order(OrderRules.CONFIRMATION_PENDING);
    CustomerOrderPharmacy shop =
        CustomerOrderPharmacy.open(
            orderId,
            pharmacyId,
            "Shop",
            12.9716,
            77.5946,
            BigDecimal.TEN,
            BigDecimal.ZERO,
            BigDecimal.ONE,
            BigDecimal.ZERO,
            0,
            BigDecimal.TEN);
    when(orders.findById(orderId)).thenReturn(Optional.of(pending));
    when(orders.lock(orderId)).thenReturn(Optional.of(pending));
    when(shops.findByOrderIdOrderByPharmacyIdAsc(orderId)).thenReturn(List.of(shop));
    pharmacy.get(orderId);
    when(lines.findByOrderIdOrderByIdAsc(orderId))
        .thenReturn(
            List.of(
                CustomerOrderLine.open(
                    orderId,
                    pharmacyId,
                    "P1",
                    "Crocin",
                    null,
                    1,
                    new BigDecimal("90"),
                    new BigDecimal("90"),
                    false)));
    when(shelf.list(pharmacyId))
        .thenReturn(
            List.of(
                new ShelfBatch(
                    "OTHER",
                    "X",
                    null,
                    false,
                    "Z",
                    "2020-01",
                    1,
                    BigDecimal.ONE,
                    BigDecimal.TEN,
                    0,
                    new BigDecimal("1")),
                new ShelfBatch(
                    "P1",
                    "Crocin",
                    null,
                    false,
                    "B1",
                    "2027-06",
                    4,
                    BigDecimal.ONE,
                    BigDecimal.TEN,
                    0,
                    new BigDecimal("90"))));
    pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"accept\"}"));
    verify(billing).sellOnline(any());
    pending.setStatus(OrderRules.CONFIRMATION_PENDING);
    pending.setPaymentStatus(OrderRules.PAID);
    pharmacy.decide(orderId, JSON.readTree("{\"decision\":\"reject\",\"reason\":\"closed\"}"));
    verify(refunds).refundCapture(pending);
    assertThatThrownBy(() -> pharmacy.decide(orderId, JSON.readTree("{\"decision\":1}")))
        .isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(pharmacy::list).isInstanceOf(ApiException.class);

    RiderLocationRepository locations = mock(RiderLocationRepository.class);
    RiderWorkRatesRepository rates = mock(RiderWorkRatesRepository.class);
    RiderBusy duty = mock(RiderBusy.class);
    RiderEarnings earnings = mock(RiderEarnings.class);
    OtpFailures failures = mock(OtpFailures.class);
    var photos = mock(in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository.class);
    RiderTripService trips =
        new RiderTripService(
            orders, shops, offers, locations, rates, duty, earnings, failures, book, views, photos,
            clock);
    CurrentPrincipal.set(new Principal(riderId, AccountKind.RIDER, null));
    CustomerOrder assigning = order(OrderRules.ASSIGNING_RIDER);
    when(orders.findByStatus(OrderRules.ASSIGNING_RIDER)).thenReturn(List.of(assigning));
    when(locations.findById(riderId))
        .thenReturn(
            Optional.of(
                RiderLocation.open(
                    riderId, new RiderRules.Fix(12.9716, 77.5946, null, null, null), NOW)));
    trips.list();
    when(orders.findById(orderId)).thenReturn(Optional.of(assigning));
    trips.get(orderId);
    when(orders.lock(orderId)).thenReturn(Optional.of(assigning));
    when(duty.busy(riderId)).thenReturn(false);
    when(orders.existsByRiderAccountIdAndStatusIn(any(), any())).thenReturn(false);
    RiderWorkRates rate = RiderWorkRates.open(NOW);
    rate.replace(10, 5, NOW);
    when(rates.findById((short) 1)).thenReturn(Optional.of(rate));
    trips.claim(orderId);
    verify(duty).setBusy(riderId, true);
    assigning.setStatus(OrderRules.RIDER_ASSIGNED);
    trips.arrivedPharmacy(orderId);
    assigning.setStatus(OrderRules.RIDER_ASSIGNED);
    assertThatThrownBy(() -> trips.parcelPhoto(orderId, new byte[] {1}, "image/jpeg", "a.jpg"))
        .isInstanceOf(ApiException.class);
    when(orders.lock(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> trips.claim(orderId)).isInstanceOf(ApiException.class);
    when(orders.lock(orderId)).thenReturn(Optional.of(assigning));
    when(orders.findById(orderId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> trips.get(orderId)).isInstanceOf(ApiException.class);
    when(orders.findById(orderId)).thenReturn(Optional.of(assigning));
    assigning.setStatus(OrderRules.RIDER_ARRIVED_PHARMACY);
    assertThatThrownBy(() -> trips.parcelPhoto(orderId, null, "image/jpeg", "a.jpg"))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> trips.parcelPhoto(orderId, new byte[0], "image/jpeg", "a.jpg"))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(
            () ->
                trips.parcelPhoto(
                    orderId, new byte[OrderRules.PHOTO_BYTES + 1], "image/jpeg", "a.jpg"))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> trips.parcelPhoto(orderId, new byte[] {1}, "image/gif", "a.jpg"))
        .isInstanceOf(ApiException.class);
    when(photos.findById(orderId)).thenReturn(Optional.empty());
    trips.parcelPhoto(orderId, new byte[] {1}, "image/jpeg", null);
    trips.parcelPhoto(orderId, new byte[] {1}, "image/png", "dir/parcel.png");
    OrderParcelPhoto stored =
        OrderParcelPhoto.open(orderId, "image/jpeg", "parcel.jpg", new byte[] {1}, NOW);
    when(photos.findById(orderId)).thenReturn(Optional.of(stored));
    trips.parcelPhoto(orderId, new byte[] {2}, "image/jpeg", "n".repeat(130));
    assertThat(stored.getBody()).containsExactly(2);
    trips.onTheWay(orderId);
    assigning.setStatus(OrderRules.RIDER_ON_THE_WAY);
    trips.arrivedCustomer(orderId);
    assigning.setStatus(OrderRules.RIDER_ARRIVED_CUSTOMER);
    trips.deliveryOtp(orderId, JSON.readTree("{\"otp\":\"" + assigning.getDeliveryOtp() + "\"}"));
    trips.payment(orderId);
    trips.deliver(orderId);
    verify(earnings).creditEarn(riderId, orderId, assigning.getRiderEarnRupees());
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
        12.9716,
        77.5946,
        "1234",
        NOW);
  }

  private static OrderViews.OrderView orderView(
      UUID id,
      String paymentMethod,
      String paymentStatus,
      String deliveryType,
      String payable,
      boolean rx,
      String city,
      String pincode,
      String name,
      String phone,
      Instant createdAt) {
    return new OrderViews.OrderView(
        id,
        OrderRules.CONFIRMATION_PENDING,
        null,
        paymentMethod,
        paymentStatus,
        deliveryType,
        null,
        null,
        null,
        "10.00",
        "0.00",
        "0.00",
        "0.00",
        "0.00",
        payable,
        0,
        "INR",
        null,
        false,
        null,
        List.of(
            new OrderViews.LineView(
                UUID.randomUUID(),
                id,
                UUID.randomUUID(),
                "DR1",
                "Crocin",
                null,
                1,
                "10.00",
                "10.00",
                rx)),
        List.of(),
        new OrderViews.AddressView("Home", "1st", null, null, city, pincode, 0, 0, name, phone),
        List.of(),
        createdAt,
        createdAt,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        List.of());
  }

  private static CustomerOrder addressId(CustomerOrder order, UUID addressId) {
    try {
      var field = CustomerOrder.class.getDeclaredField("addressId");
      field.setAccessible(true);
      field.set(order, addressId);
      return order;
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
  }
}
