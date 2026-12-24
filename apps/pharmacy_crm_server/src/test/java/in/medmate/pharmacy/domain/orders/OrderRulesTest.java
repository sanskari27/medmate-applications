package in.medmate.pharmacy.domain.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.orders.OrderRules.Lot;
import in.medmate.pharmacy.domain.orders.OrderRules.Part;
import in.medmate.pharmacy.domain.orders.OrderRules.Slice;
import in.medmate.pharmacy.domain.orders.OrderRules.Take;
import in.medmate.pharmacy.domain.orders.OrderRules.Winner;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderRulesTest {

  private static final YearMonth MONTH = YearMonth.of(2026, 12);
  private static final BigDecimal ONE = new BigDecimal("1.00");
  private static final BigDecimal TEN = new BigDecimal("10.00");

  @Test
  void supportStepsAndNewsFollowTheStatus() {
    assertThat(OrderRules.expired(OrderRules.PAYMENT_PENDING)).startsWith("Payment");
    assertThat(OrderRules.expired(OrderRules.PRESCRIPTION_PENDING)).contains("prescription");
    assertThat(OrderRules.expired(OrderRules.CONFIRMATION_PENDING)).contains("pharmacy");
    assertThat(OrderRules.open(OrderRules.DELIVERED)).isFalse();
    assertThat(OrderRules.open(OrderRules.CANCELLED)).isFalse();
    assertThat(OrderRules.open(OrderRules.RIDER_ASSIGNED)).isTrue();
    assertThat(OrderRules.reassignable(OrderRules.ASSIGNING_RIDER)).isTrue();
    assertThat(OrderRules.reassignable(OrderRules.RIDER_ASSIGNED)).isTrue();
    assertThat(OrderRules.reassignable(OrderRules.RIDER_ARRIVED_PHARMACY)).isTrue();
    assertThat(OrderRules.reassignable(OrderRules.RIDER_ON_THE_WAY)).isFalse();
    assertThat(OrderRules.reason(" Late ")).isEqualTo("Late");
    for (String wrong : new String[] {null, " ", "x".repeat(241)}) {
      assertThatThrownBy(() -> OrderRules.reason(wrong)).isInstanceOf(OrderRules.Invalid.class);
    }
    assertThat(OrderRules.news(OrderRules.PRESCRIPTION_PENDING)).isNotNull();
    assertThat(OrderRules.news(OrderRules.CONFIRMATION_PENDING)).isNotNull();
    assertThat(OrderRules.news(OrderRules.ASSIGNING_RIDER)).isNotNull();
    assertThat(OrderRules.news(OrderRules.RIDER_ASSIGNED)).isNotNull();
    assertThat(OrderRules.news(OrderRules.RIDER_ON_THE_WAY)).isNotNull();
    assertThat(OrderRules.news(OrderRules.RIDER_ARRIVED_CUSTOMER)).isNotNull();
    assertThat(OrderRules.news(OrderRules.DELIVERED)).isNotNull();
    assertThat(OrderRules.news(OrderRules.CANCELLED)).isNotNull();
    assertThat(OrderRules.news(OrderRules.RIDER_ARRIVED_PHARMACY)).isNull();
    assertThat(OrderRules.page(null)).isEqualTo(1);
    assertThat(OrderRules.page(" ")).isEqualTo(1);
    assertThat(OrderRules.page("2")).isEqualTo(2);
  }

  @Test
  void captureRefundsACancelledOrderAndSettlesAPendingOne() {
    new OrderRules();
    assertThat(OrderRules.capture(OrderRules.CANCELLED)).isEqualTo(Winner.REFUND);
    assertThat(OrderRules.capture(OrderRules.PAYMENT_PENDING)).isEqualTo(Winner.SETTLE);
    assertThat(OrderRules.capture(OrderRules.DELIVERED)).isEqualTo(Winner.IGNORE);
    assertThat(OrderRules.cancellable(OrderRules.PAYMENT_PENDING)).isTrue();
    assertThat(OrderRules.cancellable(OrderRules.PRESCRIPTION_PENDING)).isTrue();
    assertThat(OrderRules.cancellable(OrderRules.CONFIRMATION_PENDING)).isTrue();
    assertThat(OrderRules.cancellable(OrderRules.ASSIGNING_RIDER)).isFalse();
    assertThat(OrderRules.pharmacyDesk())
        .containsExactly(
            OrderRules.PAYMENT_PENDING,
            OrderRules.PRESCRIPTION_PENDING,
            OrderRules.CONFIRMATION_PENDING,
            OrderRules.ASSIGNING_RIDER,
            OrderRules.RIDER_ASSIGNED,
            OrderRules.RIDER_ARRIVED_PHARMACY);
  }

  @Test
  void codCannotBeDeliveredWhileUnpaid() {
    assertThat(OrderRules.unpaidCod("COD", OrderRules.PENDING)).isTrue();
    assertThat(OrderRules.unpaidCod("COD", OrderRules.NOT_REQUIRED)).isTrue();
    assertThat(OrderRules.unpaidCod("COD", OrderRules.FAILED)).isTrue();
    assertThat(OrderRules.unpaidCod("COD", OrderRules.PAID)).isFalse();
    assertThat(OrderRules.unpaidCod("CARD", OrderRules.PENDING)).isFalse();
    assertThat(OrderRules.codPayment(BigDecimal.ZERO)).isEqualTo(OrderRules.PAID);
    assertThat(OrderRules.codPayment(TEN)).isEqualTo(OrderRules.PENDING);
    assertThatThrownBy(() -> OrderRules.codPayment(null)).isInstanceOf(OrderRules.Invalid.class);
    assertThatThrownBy(() -> OrderRules.codPayment(new BigDecimal("-1")))
        .isInstanceOf(OrderRules.Invalid.class);
  }

  @Test
  void deliveryOtpLocksOnTheFifthFailure() {
    assertThat(OrderRules.otpResult("1234", "1234", 0)).isNull();
    assertThat(OrderRules.otpResult("1234", "0000", 0)).isEqualTo(OrderRules.OTP_WRONG);
    assertThat(OrderRules.otpResult("1234", "0000", 4)).isEqualTo(OrderRules.OTP_LOCKED);
    assertThat(OrderRules.otpResult("1234", "1234", 5)).isEqualTo(OrderRules.OTP_LOCKED);
    assertThat(OrderRules.otpResult(null, "1234", 0)).isEqualTo(OrderRules.OTP_WRONG);
    assertThat(OrderRules.otpResult("1234", null, 0)).isEqualTo(OrderRules.OTP_WRONG);
    assertThat(OrderRules.matches("1234", "12345")).isFalse();
    assertThat(OrderRules.otp(new Random(1))).hasSize(4);
  }

  @Test
  void refundKeepsThePlatformFeeAndIgnoresCod() {
    assertThat(OrderRules.refundAmount("COD", OrderRules.PAID, TEN, ONE)).isNull();
    assertThat(OrderRules.refundAmount("CARD", OrderRules.PENDING, TEN, ONE)).isNull();
    assertThat(OrderRules.refundAmount("UPI", OrderRules.PAID, null, ONE)).isNull();
    assertThat(OrderRules.refundAmount("CARD", OrderRules.PAID, TEN, null))
        .isEqualByComparingTo(TEN);
    assertThat(OrderRules.refundAmount("CARD", OrderRules.PAID, TEN, ONE))
        .isEqualByComparingTo("9.00");
    assertThat(OrderRules.refundAmount("CARD", OrderRules.PAID, ONE, ONE))
        .isEqualByComparingTo("0.00");
    assertThat(OrderRules.refundAmount("UPI", OrderRules.PAID, ONE, TEN))
        .isEqualByComparingTo("0.00");
    UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
    assertThat(OrderRules.refundId(id)).doesNotContain("-");
  }

  @Test
  void onlinePayableAndWalletRoom() {
    assertThat(OrderRules.online("CARD")).isTrue();
    assertThat(OrderRules.online("UPI")).isTrue();
    assertThat(OrderRules.online("COD")).isFalse();
    OrderRules.onlinePayable("COD", new BigDecimal("0.50"));
    assertThatThrownBy(() -> OrderRules.onlinePayable("CARD", new BigDecimal("0.50")))
        .hasMessage(OrderRules.MIN_ONLINE);
    assertThatThrownBy(() -> OrderRules.onlinePayable("UPI", null))
        .hasMessage(OrderRules.MIN_ONLINE);
    OrderRules.onlinePayable("CARD", ONE);
    assertThat(OrderRules.walletRoom(null, true)).isZero();
    assertThat(OrderRules.walletRoom(BigDecimal.ZERO, false)).isZero();
    assertThat(OrderRules.walletRoom(ONE, true)).isZero();
    assertThat(OrderRules.walletRoom(new BigDecimal("50.90"), true)).isEqualTo(49);
    assertThat(OrderRules.walletRoom(new BigDecimal("50.90"), false)).isEqualTo(50);
    assertThat(OrderRules.walletRoom(new BigDecimal("0.40"), false)).isZero();
  }

  @Test
  void keysPhonesNamesAndDecisions() {
    assertThat(OrderRules.idempotency("  key  ")).isEqualTo("key");
    assertThatThrownBy(() -> OrderRules.idempotency(null)).hasMessage(OrderRules.KEY);
    assertThatThrownBy(() -> OrderRules.idempotency("  ")).hasMessage(OrderRules.KEY);
    assertThatThrownBy(() -> OrderRules.idempotency("k".repeat(81)))
        .hasMessage(OrderRules.KEY_LONG);
    assertThat(OrderRules.nationalPhone("+91 98000 11122:")).isEqualTo("9800011122");
    assertThatThrownBy(() -> OrderRules.nationalPhone(null)).hasMessage(OrderRules.PHONE);
    assertThatThrownBy(() -> OrderRules.nationalPhone("123")).hasMessage(OrderRules.PHONE);
    assertThat(OrderRules.customerName(null)).isEqualTo("Customer");
    assertThat(OrderRules.customerName("  ")).isEqualTo("Customer");
    assertThat(OrderRules.customerName("  Asha  ")).isEqualTo("Asha");
    assertThat(OrderRules.customerName("n".repeat(90))).hasSize(80);
    assertThat(OrderRules.lineName(null, "P1")).isEqualTo("P1");
    assertThat(OrderRules.lineName("  ", "P1")).isEqualTo("P1");
    assertThat(OrderRules.lineName(" Crocin ", "P1")).isEqualTo("Crocin");
    assertThat(OrderRules.lineName("n".repeat(130), "P1")).hasSize(120);
    assertThat(OrderRules.decision("accept", null)).isEqualTo("accept");
    assertThat(OrderRules.decision("approve", null)).isEqualTo("accept");
    assertThat(OrderRules.decision("reject", "closed")).isEqualTo("reject");
    assertThatThrownBy(() -> OrderRules.decision("hold", null)).hasMessage(OrderRules.DECISION);
    assertThatThrownBy(() -> OrderRules.decision("reject", null)).hasMessage(OrderRules.REASON);
    assertThatThrownBy(() -> OrderRules.decision("reject", "  ")).hasMessage(OrderRules.REASON);
    assertThatThrownBy(() -> OrderRules.decision("reject", "r".repeat(241)))
        .hasMessage(OrderRules.REASON);
    assertThat(OrderRules.tender("CARD")).isEqualTo("card");
    assertThat(OrderRules.tender("UPI")).isEqualTo("upi");
    assertThat(OrderRules.tender("COD")).isEqualTo("cod");
    assertThat(OrderRules.eta(1).low()).isEqualTo(15);
    assertThat(OrderRules.eta(1).high()).isEqualTo(30);
    assertThat(OrderRules.eta(2.1).low()).isEqualTo(25);
    assertThat(OrderRules.eta(-1)).isNull();
    assertThat(
            OrderRules.desk(null, null, null, null, null, null, null, null, null, null, null)
                .page())
        .isEqualTo(1);
    assertThatThrownBy(
            () -> OrderRules.desk("0", null, null, null, null, null, null, null, null, null, null))
        .hasMessage(OrderRules.PAGE);
    assertThatThrownBy(() -> OrderRules.window("2147483647", "100")).hasMessage(OrderRules.PAGE);
    assertThatThrownBy(() -> OrderRules.tender("CASH")).hasMessage(OrderRules.METHOD);
  }

  @Test
  void arrivalFixAndEarn() {
    Instant now = Instant.parse("2026-12-13T10:00:00Z");
    assertThat(OrderRules.fresh(null, now)).isFalse();
    assertThat(OrderRules.fresh(now, null)).isFalse();
    assertThat(OrderRules.fresh(now.minusSeconds(31), now)).isFalse();
    assertThat(OrderRules.fresh(now.plusSeconds(6), now)).isFalse();
    assertThat(OrderRules.fresh(now.minusSeconds(10), now)).isTrue();
    assertThat(OrderRules.km(12.97, 77.59, 12.97, 77.59)).isZero();
    assertThat(OrderRules.arrived(12.9716, 77.5946, 12.9716, 77.5946)).isTrue();
    assertThat(OrderRules.arrived(12.9716, 77.5946, 13.0, 77.7)).isFalse();
    assertThat(OrderRules.earn(null, null, 1)).isZero();
    assertThat(OrderRules.earn(-1, -2, 3)).isZero();
    assertThat(OrderRules.earn(10, 2, Double.NaN)).isEqualTo(10);
    assertThat(OrderRules.earn(10, 2, -1)).isEqualTo(10);
    assertThat(OrderRules.earn(10, 5, 1.2)).isEqualTo(16);
    assertThat(OrderRules.earn(Integer.MAX_VALUE, Integer.MAX_VALUE, 2))
        .isEqualTo(Integer.MAX_VALUE);
    assertThat(OrderRules.denied(null, now)).isFalse();
    assertThat(OrderRules.denied(now, null)).isFalse();
    assertThat(OrderRules.denied(now.minusSeconds(10), now)).isTrue();
    assertThat(OrderRules.denied(now.minusSeconds(301), now)).isFalse();
  }

  @Test
  void wavesStepsAndStock() {
    assertThat(OrderRules.nextWave(OrderRules.NEAR)).isEqualTo(OrderRules.WIDE);
    assertThat(OrderRules.nextWave(OrderRules.WIDE)).isEqualTo(OrderRules.GRACE);
    assertThat(OrderRules.nextWave(OrderRules.GRACE)).isEqualTo(OrderRules.WIDE_RETRY);
    assertThat(OrderRules.nextWave(OrderRules.WIDE_RETRY)).isEqualTo(OrderRules.NEAR);
    assertThatThrownBy(() -> OrderRules.nextWave("FAR")).hasMessage(OrderRules.WAVE);
    assertThat(OrderRules.offersRiders(OrderRules.NEAR)).isTrue();
    assertThat(OrderRules.offersRiders(OrderRules.GRACE)).isFalse();
    assertThat(OrderRules.carrying(OrderRules.RIDER_ASSIGNED)).isTrue();
    assertThat(OrderRules.carrying(OrderRules.RIDER_ARRIVED_PHARMACY)).isTrue();
    assertThat(OrderRules.carrying(OrderRules.RIDER_ON_THE_WAY)).isTrue();
    assertThat(OrderRules.carrying(OrderRules.RIDER_ARRIVED_CUSTOMER)).isTrue();
    assertThat(OrderRules.carrying(OrderRules.DELIVERED)).isFalse();
    OrderRules.step(OrderRules.RIDER_ASSIGNED, OrderRules.RIDER_ARRIVED_PHARMACY);
    OrderRules.step(OrderRules.RIDER_ARRIVED_PHARMACY, OrderRules.RIDER_ON_THE_WAY);
    OrderRules.step(OrderRules.RIDER_ON_THE_WAY, OrderRules.RIDER_ARRIVED_CUSTOMER);
    OrderRules.step(OrderRules.RIDER_ARRIVED_CUSTOMER, OrderRules.DELIVERED);
    assertThatThrownBy(() -> OrderRules.step(OrderRules.DELIVERED, OrderRules.DELIVERED))
        .hasMessage(OrderRules.STEP);
    assertThatThrownBy(() -> OrderRules.step(OrderRules.RIDER_ASSIGNED, null))
        .hasMessage(OrderRules.STEP);
    assertThat(OrderRules.opening(false)).isEqualTo(OrderRules.PRESCRIPTION_PENDING);
    assertThat(OrderRules.opening(true)).isEqualTo(OrderRules.CONFIRMATION_PENDING);
    assertThat(OrderRules.doctor(" Dr Rao ")).isEqualTo("Dr Rao");
    assertThatThrownBy(() -> OrderRules.doctor(null)).hasMessage(OrderRules.DOCTOR);
    assertThatThrownBy(() -> OrderRules.doctor("a".repeat(121))).hasMessage(OrderRules.DOCTOR);
    OrderRules.requireStock(2, 2);
    assertThatThrownBy(() -> OrderRules.requireStock(1, 2)).hasMessage(OrderRules.STOCK);
    assertThat(OrderRules.sameMoney(null, ONE)).isFalse();
    assertThat(OrderRules.sameMoney(ONE, null)).isFalse();
    assertThat(OrderRules.sameMoney(new BigDecimal("1"), new BigDecimal("1.00"))).isTrue();
    assertThat(OrderRules.sameMoney(ONE, TEN)).isFalse();
    assertThat(OrderRules.text(new BigDecimal("1"))).isEqualTo("1.00");
  }

  @Test
  void splitPutsTheRemainderOnTheLastPharmacy() {
    assertThatThrownBy(() -> OrderRules.split(null, ONE, ONE, ONE, 0)).hasMessage(OrderRules.EMPTY);
    assertThatThrownBy(() -> OrderRules.split(List.of(), ONE, ONE, ONE, 0))
        .hasMessage(OrderRules.EMPTY);
    UUID low = UUID.fromString("00000000-0000-4000-8000-000000000001");
    UUID high = UUID.fromString("00000000-0000-4000-8000-000000000002");
    List<Slice> one =
        OrderRules.split(
            List.of(new Part(high, TEN)), ONE, new BigDecimal("2.00"), new BigDecimal("3.00"), 4);
    assertThat(one).hasSize(1);
    assertThat(one.get(0).payable()).isEqualByComparingTo("10.00");
    List<Slice> two =
        OrderRules.split(
            List.of(new Part(high, new BigDecimal("30.00")), new Part(low, TEN)),
            new BigDecimal("4.00"),
            new BigDecimal("3.00"),
            new BigDecimal("3.00"),
            10);
    assertThat(two.get(0).pharmacyId()).isEqualTo(low);
    OrderRules.split(
        List.of(new Part(low, TEN), new Part(high, TEN)),
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        0);
    assertThat(two.get(0).payable().add(two.get(1).payable())).isEqualByComparingTo("32.00");
    List<Slice> emptyMerchandise =
        OrderRules.split(
            List.of(new Part(low, BigDecimal.ZERO), new Part(high, BigDecimal.ZERO)),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0);
    assertThat(emptyMerchandise.get(0).wallet()).isZero();
    assertThat(emptyMerchandise.get(1).payable()).isEqualByComparingTo("0.00");
  }

  @Test
  void allocateSkipsUnsellableLotsAndKeepsFifo() {
    BigDecimal price = new BigDecimal("1.00");
    List<Lot> lots = new ArrayList<>();
    lots.add(null);
    lots.addAll(
        List.of(
            new Lot("zero", "2027-01", 0, 0, price),
            new Lot("missing-price", "2027-01", 1, 0, null),
            new Lot("free", "2027-01", 1, 0, BigDecimal.ZERO),
            new Lot("bad-gst", "2027-01", 1, 3, price),
            new Lot("no-expiry", null, 1, 0, price),
            new Lot("blank", " ", 1, 0, price),
            new Lot("text", "nope", 1, 0, price),
            new Lot("old", "2020-01", 1, 0, price),
            new Lot("gst0", "2027-01", 1, 0, price),
            new Lot("gst5", "2027-02", 1, 5, price),
            new Lot("gst12", "2027-03", 1, 12, price),
            new Lot("gst18", "2027-04", 1, 18, price),
            new Lot("rest", "2027-05", 5, 0, price)));
    List<Take> taken = OrderRules.allocate(lots, 4, MONTH);
    assertThat(taken).extracting(Take::batchNo).containsExactly("gst0", "gst5", "gst12", "gst18");
    assertThat(OrderRules.allocate(List.of(new Lot("rest", "2027-05", 5, 0, price)), 0, MONTH))
        .isEmpty();
    assertThatThrownBy(
            () -> OrderRules.allocate(List.of(new Lot("bad", "nope", 1, 0, price)), 1, MONTH))
        .hasMessage(OrderRules.STOCK);
    assertThatThrownBy(() -> OrderRules.allocate(null, 1, MONTH)).hasMessage(OrderRules.STOCK);
    assertThatThrownBy(
            () -> OrderRules.allocate(List.of(new Lot("old", "2020-01", 1, 0, price)), 1, MONTH))
        .hasMessage(OrderRules.STOCK);
  }

  @Test
  void deskFiltersPhotosAndThePrescriptionQueue() {
    UUID shop = UUID.randomUUID();
    UUID other = UUID.randomUUID();
    assertThatThrownBy(() -> OrderRules.weighted(null, BigDecimal.ONE))
        .hasMessage(OrderRules.EMPTY);
    assertThatThrownBy(() -> OrderRules.weighted(List.of(), BigDecimal.ONE))
        .hasMessage(OrderRules.EMPTY);
    assertThat(OrderRules.weighted(List.of(new Part(shop, TEN), new Part(other, ONE)), null))
        .containsExactly(new BigDecimal("0.00"), new BigDecimal("0.00"));
    assertThat(OrderRules.eta(-1)).isNull();
    assertThat(OrderRules.eta(Double.NaN)).isNull();
    assertThat(OrderRules.eta(0).low()).isEqualTo(15);
    assertThat(OrderRules.eta(2.2).low()).isEqualTo(25);
    assertThat(OrderRules.photoType("image/jpeg")).isEqualTo("image/jpeg");
    assertThat(OrderRules.photoType("image/png")).isEqualTo("image/png");
    assertThatThrownBy(() -> OrderRules.photoType("image/gif")).hasMessage(OrderRules.PHOTO_TYPE);
    assertThat(OrderRules.photoName(null)).isEqualTo("parcel.jpg");
    assertThat(OrderRules.photoName("  ")).isEqualTo("parcel.jpg");
    assertThat(OrderRules.photoName("dir/parcel.png")).isEqualTo("parcel.png");
    assertThat(OrderRules.photoName("dir\\ ")).isEqualTo("parcel.jpg");
    assertThat(OrderRules.photoName("n".repeat(130))).hasSize(120);
    assertThat(OrderRules.prescriptionQueue(null)).containsExactly(OrderRules.PRESCRIPTION_PENDING);
    assertThat(OrderRules.prescriptionQueue("  ")).containsExactly(OrderRules.PRESCRIPTION_PENDING);
    assertThatThrownBy(
            () ->
                OrderRules.desk(
                    null, "101", null, null, null, null, null, null, null, null, "newest"))
        .hasMessage(OrderRules.PAGE);
    assertThat(
            OrderRules.desk(
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "2026-01-01T00:00:00Z",
                    null,
                    "newest")
                .from())
        .isNotNull();
    assertThat(OrderRules.prescriptionQueue(" rejected ")).containsExactly(OrderRules.CANCELLED);
    assertThat(OrderRules.prescriptionQueue("forwarded")).contains(OrderRules.DELIVERED);
    assertThat(OrderRules.prescriptionQueue("all")).contains(OrderRules.CANCELLED);
    assertThatThrownBy(() -> OrderRules.prescriptionQueue("nope"))
        .hasMessage(OrderRules.FILTER_STATUS);
    assertThat(OrderRules.like("A%b_c\\d")).isEqualTo("%a\\%b\\_c\\\\d%");
    assertThat(
            OrderRules.desk(null, null, "  ", null, null, null, null, null, null, null, null)
                .sort())
        .isEqualTo("newest");
    assertThat(
            OrderRules.desk(
                    "2",
                    "10",
                    " crocin ",
                    "delivered",
                    "paid",
                    "cod",
                    "standard",
                    "required",
                    "2026-01-01T00:00:00Z",
                    "2026-02-01T00:00:00Z",
                    "oldest")
                .query())
        .isEqualTo("crocin");
    assertThat(
            OrderRules.desk(null, null, null, null, null, null, null, "none", null, null, "payable")
                .prescription())
        .isEqualTo("none");
    assertThatThrownBy(
            () -> OrderRules.desk(" ", null, null, null, null, null, null, null, null, null, null))
        .hasMessage(OrderRules.PAGE);
    assertThatThrownBy(
            () -> OrderRules.desk("0", null, null, null, null, null, null, null, null, null, null))
        .hasMessage(OrderRules.PAGE);
    assertThatThrownBy(
            () -> OrderRules.desk("x", null, null, null, null, null, null, null, null, null, null))
        .hasMessage(OrderRules.PAGE);
    assertThatThrownBy(
            () ->
                OrderRules.desk(
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "2026-02-01T00:00:00Z",
                    "2026-01-01T00:00:00Z",
                    null))
        .hasMessage(OrderRules.FROM_AFTER);
    assertThatThrownBy(
            () ->
                OrderRules.desk(null, null, null, "nope", null, null, null, null, null, null, null))
        .hasMessage(OrderRules.FILTER_STATUS);
    assertThatThrownBy(
            () ->
                OrderRules.desk(null, null, null, null, "nope", null, null, null, null, null, null))
        .hasMessage("Payment status filter is not recognised");
    assertThatThrownBy(
            () ->
                OrderRules.desk(null, null, null, null, null, "nope", null, null, null, null, null))
        .hasMessage("Payment method filter is not recognised");
    assertThatThrownBy(
            () ->
                OrderRules.desk(null, null, null, null, null, null, "nope", null, null, null, null))
        .hasMessage("Delivery type filter is not recognised");
    assertThatThrownBy(
            () ->
                OrderRules.desk(null, null, null, null, null, null, null, "nope", null, null, null))
        .hasMessage("Prescription filter is not recognised");
    assertThatThrownBy(
            () ->
                OrderRules.desk(
                    null, null, null, null, null, null, null, "any", null, null, "sideways"))
        .hasMessage("Sort is not recognised");
    assertThatThrownBy(
            () ->
                OrderRules.desk(
                    null, null, null, null, null, null, null, null, "yesterday", null, null))
        .hasMessage(OrderRules.DATE);
  }

  @Test
  void csvQuotesOnlineOrderRows() {
    assertThat(OrderRules.csv(List.of()))
        .isEqualTo("id,customer,phone,delivery,payment,items,payable,status,placed\n");
    assertThat(
            OrderRules.csv(
                List.of(
                    new OrderRules.OrderCsvRow(
                        "ord-1",
                        "A\"da",
                        "9886012345",
                        "delivery",
                        "cod",
                        2,
                        "120.00",
                        "CONFIRMATION_PENDING",
                        "now"),
                    new OrderRules.OrderCsvRow(null, null, null, null, null, 0, null, null, null))))
        .contains("\"A\"\"da\"");
  }
}
