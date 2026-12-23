package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.cart.CartQuote.Alternative;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.CartQuote.CouponQuote;
import in.medmate.pharmacy.application.cart.CartQuote.Line;
import in.medmate.pharmacy.application.cart.CartQuote.PayMethod;
import in.medmate.pharmacy.application.cart.CartQuote.Prescription;
import in.medmate.pharmacy.application.cart.CartQuote.Totals;
import in.medmate.pharmacy.application.cart.CartService;
import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.application.orders.ports.Payments.Session;
import in.medmate.pharmacy.application.stock.ShelfBatch;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.domain.customer.AddressRules.Draft;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderCheckoutRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class CheckoutServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final CustomerOrderRepository orders = mock(CustomerOrderRepository.class);
  private final CustomerOrderLineRepository lines = mock(CustomerOrderLineRepository.class);
  private final CustomerOrderPharmacyRepository shops = mock(CustomerOrderPharmacyRepository.class);
  private final OrderCheckoutRepository checkouts = mock(OrderCheckoutRepository.class);
  private final CartService carts = mock(CartService.class);
  private final ShelfMoves shelf = mock(ShelfMoves.class);
  private final CouponService coupons = mock(CouponService.class);
  private final CustomerWallet wallet = mock(CustomerWallet.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
  private final PrescriptionStatus prescriptions = mock(PrescriptionStatus.class);
  private final Payments payments = mock(Payments.class);
  private final OrderBook book = mock(OrderBook.class);
  private final OrderRewards rewards = mock(OrderRewards.class);
  private final OrderViews views = mock(OrderViews.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final CheckoutService service =
      new CheckoutService(
          orders,
          lines,
          shops,
          checkouts,
          carts,
          shelf,
          coupons,
          wallet,
          accounts,
          pharmacies,
          addresses,
          prescriptions,
          payments,
          book,
          rewards,
          views,
          clock);
  private final UUID accountId = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private final UUID pharmacyId = UUID.fromString("00000000-0000-4000-8000-000000000001");

  @BeforeEach
  void signIn() {
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    when(orders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(lines.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(shops.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(checkouts.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(views.showAll(any(), org.mockito.ArgumentMatchers.eq(true))).thenReturn(List.of());
    when(prescriptions.of(any(), any())).thenReturn("approved");
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void walletFlagRejectsANonObject() throws Exception {
    assertThat(CheckoutService.walletFlag(null)).isFalse();
    assertThat(CheckoutService.walletFlag(JSON.readTree("null"))).isFalse();
    assertThat(CheckoutService.walletFlag(JSON.readTree("{}"))).isFalse();
    assertThat(CheckoutService.walletFlag(JSON.readTree("{\"applyWallet\":null}"))).isFalse();
    assertThat(CheckoutService.walletFlag(JSON.readTree("{\"applyWallet\":true}"))).isTrue();
    assertThat(CheckoutService.walletFlag(JSON.readTree("{\"applyWallet\":false}"))).isFalse();
    assertThatThrownBy(() -> CheckoutService.walletFlag(JSON.readTree("[]")))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> CheckoutService.walletFlag(JSON.readTree("{\"applyWallet\":1}")))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void retryReturnsTheSameOrdersWithoutClearingAgain() {
    CustomerOrder existing = order();
    existing.setRewardGranted(false);
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(accountId, "key"))
        .thenReturn(List.of(existing));
    service.checkout("key", null);
    verify(carts, never()).clear(any());
    verify(rewards).schedule(List.of(existing.getId()));
    existing.setRewardGranted(true);
    service.checkout("key", null);
    verify(rewards).schedule(List.of(existing.getId()));
  }

  @Test
  void aRacingCheckoutReturnsTheWinnerOrConflicts() {
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(accountId, "key"))
        .thenReturn(List.of(), List.of());
    when(checkouts.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("race"));
    assertThatThrownBy(() -> service.checkout("key", null)).hasMessage(OrderRules.BLOCKED);
    CustomerOrder existing = order();
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(accountId, "key"))
        .thenReturn(List.of(), List.of(existing));
    service.checkout(" key ", null);
    verify(rewards).schedule(any());
  }

  @Test
  void codCheckoutRepricesStockAndRedeemsACoupon() throws Exception {
    ready("COD", "105.00", true);
    when(coupons.redeem(any(), any(), any(), any())).thenReturn(null);
    service.checkout("key", JSON.readTree("{\"applyWallet\":false}"));
    verify(coupons).redeem(accountId, "SAVE", pharmacyId, "key");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    service.checkout("other", null);
    verify(carts, atLeastOnce()).clear(accountId);
    verify(rewards, atLeastOnce()).schedule(any());
    verify(shelf, atLeastOnce()).list(pharmacyId);
  }

  @Test
  void cardCheckoutOpensASessionAndCanSpendWallet() throws Exception {
    ready("CARD", "105.00", true);
    when(wallet.debit(accountId, 104)).thenReturn(20);
    when(payments.open(any())).thenReturn(new Session("cf-1", "sess-1"));
    Pharmacy named = new Pharmacy(pharmacyId, accountId, NOW);
    named.applyProfile(
        new Pharmacy.OutletDraft(
            "Shop", null, null, null, null, null, null, 12.9, 77.5, "[]", null, null, null, null,
            null, null, null, null, false, false, null, null, null, true, false, false, false,
            null),
        false,
        NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(named));
    service.checkout("key", JSON.readTree("{\"applyWallet\":true}"));
    verify(payments).open(any());
    verify(wallet).debit(accountId, 104);
    when(carts.get()).thenReturn(cart("CARD", "1.00", true, true, "BAD"));
    service.checkout("tight", JSON.readTree("{\"applyWallet\":true}"));
    verify(wallet, never()).debit(accountId, 0);
  }

  @Test
  void checkoutRejectsABlockedCartADisabledMethodAndAShortPhone() {
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(any(), any())).thenReturn(List.of());
    when(carts.get()).thenReturn(cart("COD", "10.00", false, false, null));
    assertThatThrownBy(() -> service.checkout("key", null)).hasMessage(OrderRules.BLOCKED);
    Cart shut = mock(Cart.class);
    when(shut.checkoutBlockers()).thenReturn(List.of("PHARMACY_CLOSED"));
    when(carts.get()).thenReturn(shut);
    assertThatThrownBy(() -> service.checkout("key", null))
        .isInstanceOf(ApiException.class)
        .hasMessage("The pharmacy is closed right now");
    verify(orders, never()).save(any());
    when(carts.get()).thenReturn(cart("COD", "10.00", true, false, null));
    assertThatThrownBy(
            () -> service.checkout("key", JSON.readTree("{\"expectedPayable\":\"9.00\"}")))
        .hasMessage(OrderRules.CHANGED);
    assertThatThrownBy(
            () -> service.checkout("key", JSON.readTree("{\"expectedPayable\":\"10.00\"}")))
        .hasMessage(OrderRules.METHOD);
    assertThatThrownBy(() -> service.checkout("key", JSON.readTree("{}")))
        .hasMessage(OrderRules.METHOD);
    assertThatThrownBy(() -> service.checkout("key", null))
        .isInstanceOf(ApiException.class)
        .hasMessage(OrderRules.METHOD);
    when(carts.get()).thenReturn(cart("CARD", "0.50", true, true, null));
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919800011122", "customer", "Asha", NOW)));
    when(addresses.findByAccountIdAndSelectedTrue(accountId)).thenReturn(Optional.of(address()));
    when(shelf.list(pharmacyId)).thenReturn(List.of(batch(5)));
    assertThatThrownBy(() -> service.checkout("key", null)).hasMessage(OrderRules.MIN_ONLINE);
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "12", "customer", null, NOW)));
    when(carts.get()).thenReturn(cart("COD", "10.00", true, true, null));
    assertThatThrownBy(() -> service.checkout("key", null)).hasMessage(OrderRules.PHONE);
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.checkout("key", null)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.RIDER, null));
    assertThatThrownBy(() -> service.checkout("key", null)).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(any(), any())).thenReturn(List.of());
    when(carts.get()).thenReturn(cart("COD", "10.00", true, true, "BAD"));
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919800011122", "customer", "Asha", NOW)));
    when(addresses.findByAccountIdAndSelectedTrue(accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.checkout("missing-address", null))
        .hasMessage(OrderRules.BLOCKED);
    when(addresses.findByAccountIdAndSelectedTrue(accountId)).thenReturn(Optional.of(address()));
    when(shelf.list(pharmacyId)).thenReturn(List.of(batch(0)));
    assertThatThrownBy(() -> service.checkout("short", null)).hasMessage(OrderRules.STOCK);
    when(carts.get())
        .thenReturn(
            new Cart(
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                new Prescription(false, List.of()),
                new Totals(
                    "INR", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00"),
                List.of(new PayMethod("COD", true, null)),
                List.of(),
                "chosen",
                null,
                true,
                List.of(),
                "COD",
                "STANDARD",
                null,
                null));
    assertThatThrownBy(() -> service.checkout("empty", null)).hasMessage(OrderRules.EMPTY);
    when(carts.get()).thenReturn(cart(null, "10.00", true, true, null));
    assertThatThrownBy(() -> service.checkout("method", null)).hasMessage(OrderRules.METHOD);
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919800011122", "customer", "Asha", NOW)));
    when(addresses.findByAccountIdAndSelectedTrue(accountId)).thenReturn(Optional.of(address()));
    when(carts.get()).thenReturn(rxCart(null));
    assertThatThrownBy(() -> service.checkout("unassigned", null)).hasMessage(OrderRules.EMPTY);
    when(carts.get()).thenReturn(rxCart(pharmacyId));
    when(shelf.list(pharmacyId))
        .thenReturn(
            List.of(
                new ShelfBatch(
                    "OTHER",
                    "X",
                    null,
                    false,
                    "Z",
                    "2027-06",
                    1,
                    BigDecimal.ONE,
                    BigDecimal.TEN,
                    0,
                    new BigDecimal("1")),
                batch(4)));
    when(pharmacies.findById(pharmacyId))
        .thenReturn(Optional.of(new Pharmacy(pharmacyId, accountId, NOW)));
    service.checkout("rx", null);
  }

  private Cart rxCart(UUID assigned) {
    Line line =
        new Line(
            "P1", "Crocin", null, 1, assigned, "100.00", "90.00", "90.00", true, true, List.of());
    return new Cart(
        List.of(line),
        List.of(),
        List.of(),
        List.of(),
        null,
        new Prescription(true, List.of()),
        new Totals(
            "INR", "90.00", "0.00", "0.00", "0.00", "10.00", "5.00", "0.00", "0.00", "105.00"),
        List.of(new PayMethod("COD", true, null)),
        List.of(),
        "chosen",
        null,
        true,
        List.of(),
        "COD",
        "STANDARD",
        null,
        null);
  }

  private void ready(String method, String payable, boolean prescription) {
    when(orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(any(), any())).thenReturn(List.of());
    when(carts.get()).thenReturn(cart(method, payable, true, true, prescription ? "SAVE" : null));
    when(accounts.findById(accountId))
        .thenReturn(
            Optional.of(new Account(accountId, "+919800011122", "customer", "  Asha  ", NOW)));
    when(addresses.findByAccountIdAndSelectedTrue(accountId)).thenReturn(Optional.of(address()));
    when(shelf.list(pharmacyId)).thenReturn(List.of(batch(0), batch(5)));
    when(pharmacies.findById(pharmacyId))
        .thenReturn(Optional.of(new Pharmacy(pharmacyId, accountId, NOW)));
  }

  private Cart cart(
      String method, String payable, boolean allowed, boolean enabled, String coupon) {
    Line line =
        new Line(
            "P1",
            "Crocin",
            null,
            1,
            pharmacyId,
            "100.00",
            "90.00",
            "90.00",
            true,
            false,
            List.<Alternative>of());
    return new Cart(
        List.of(line),
        List.of(),
        List.of(),
        List.of(),
        coupon == null ? null : new CouponQuote(coupon, coupon.equals("BAD") ? "no" : null),
        new Prescription(false, List.of()),
        new Totals(
            "INR", "90.00", "0.00", "0.00", "0.00", "10.00", "5.00", "0.00", "0.00", payable),
        List.of(new PayMethod("X", false, null), new PayMethod(method, enabled, null)),
        List.of(),
        "chosen",
        null,
        allowed,
        List.of(),
        method,
        "STANDARD",
        null,
        null);
  }

  private DeliveryAddress address() {
    return DeliveryAddress.create(
        accountId,
        new Draft(
            "Home",
            "12 Street",
            null,
            null,
            "Bengaluru",
            "560001",
            12.97,
            77.59,
            "Asha",
            "9800011122",
            false,
            false,
            false,
            false,
            true,
            null),
        NOW);
  }

  private ShelfBatch batch(int qty) {
    return new ShelfBatch(
        "P1",
        "Crocin",
        null,
        false,
        "B1",
        "2027-06",
        qty,
        BigDecimal.ONE,
        BigDecimal.TEN,
        0,
        new BigDecimal("90.00"));
  }

  private CustomerOrder order() {
    return CustomerOrder.open(
        UUID.randomUUID(),
        accountId,
        "key",
        null,
        "COD",
        "STANDARD",
        null,
        null,
        OrderRules.CONFIRMATION_PENDING,
        OrderRules.PENDING,
        new BigDecimal("90.00"),
        BigDecimal.ZERO.setScale(2),
        BigDecimal.ZERO.setScale(2),
        new BigDecimal("10.00"),
        new BigDecimal("5.00"),
        new BigDecimal("105.00"),
        0,
        "Asha",
        "9800011122",
        12.9,
        77.5,
        "1234",
        NOW);
  }

  @Test
  void deliveryInstructionsAreTrimmedAndRejectedWhenTheyAreNotText() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    assertThat(CheckoutService.instructions(mapper.readTree("[]"), "note")).isEqualTo("note");
    assertThat(CheckoutService.instructions(mapper.readTree("{}"), "note")).isEqualTo("note");
    assertThat(CheckoutService.instructions(null, null)).isNull();
    assertThat(CheckoutService.instructions(null, "  hi   there ")).isEqualTo("hi there");
    assertThat(CheckoutService.instructions(null, "   ")).isNull();
    assertThatThrownBy(() -> CheckoutService.instructions(null, "x".repeat(241)))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(
            () ->
                CheckoutService.instructions(mapper.readTree("{\"deliveryInstructions\":1}"), null))
        .isInstanceOf(ApiException.class);
    assertThat(
            CheckoutService.instructions(
                mapper.readTree("{\"deliveryInstructions\":\" door \"}"), "note"))
        .isEqualTo("door");
  }
}
