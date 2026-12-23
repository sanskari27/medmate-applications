package in.medmate.pharmacy.domain.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CartRulesTest {

  private static final UUID LOW = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID HIGH = UUID.fromString("00000000-0000-4000-8000-000000000002");

  @Test
  void newLineStopsAtFifty() {
    new CartRules();
    CartRules.room(49, false);
    CartRules.room(50, true);
    assertThatThrownBy(() -> CartRules.room(50, false))
        .isInstanceOf(CartRules.Invalid.class)
        .hasMessage(CartRules.FULL);
  }

  @Test
  void flatCouponIsSubtractedOnce() {
    CartRules.StackMoney money =
        CartRules.stack(
            List.of(
                new CartRules.Group(LOW, new BigDecimal("180.00"), List.of("A")),
                new CartRules.Group(HIGH, new BigDecimal("90.00"), List.of("B"))),
            new BigDecimal("50.00"));

    assertThat(money.discount()).isEqualByComparingTo("50.00");
    assertThat(money.estimated()).isEqualByComparingTo("220.00");
    assertThat(money.payables()).containsExactly(new BigDecimal("180.00"), new BigDecimal("90.00"));
    assertThat(CartRules.stack(List.of(), new BigDecimal("50.00")).discount())
        .isEqualByComparingTo("0.00");
    assertThat(CartRules.once(null, new BigDecimal("10.00"))).isEqualByComparingTo("0.00");
    assertThat(CartRules.once(new BigDecimal("5.00"), new BigDecimal("0.00")))
        .isEqualByComparingTo("0.00");
    assertThat(CartRules.once(new BigDecimal("80.00"), new BigDecimal("40.00")))
        .isEqualByComparingTo("40.00");
    assertThat(CartRules.once(new BigDecimal("10.00"), new BigDecimal("40.00")))
        .isEqualByComparingTo("10.00");
  }

  @Test
  void unknownPharmacyIsRejected() {
    CartRules.known(0, 0);
    CartRules.known(2, 2);
    assertThatThrownBy(() -> CartRules.known(1, 0)).hasMessage(CartRules.PHARMACY);
  }

  @Test
  void lineAndPharmacyAndCouponInputs() {
    assertThat(CartRules.line(Map.of("productId", "  CART1  ", "qty", 2)).productId())
        .isEqualTo("CART1");
    assertThat(CartRules.line(Map.of("productId", "CART1", "qty", 2)).qty()).isEqualTo(2);
    assertThat(CartRules.line(Map.of("productId", "CART1", "qty", 99)).qty()).isEqualTo(99);
    assertThat(CartRules.line(Map.of("productId", "CART1", "qty", 2L)).qty()).isEqualTo(2);
    assertThat(CartRules.line(Map.of("productId", "CART1", "qty", new BigDecimal("1.00"))).qty())
        .isEqualTo(1);
    assertThat(CartRules.productKey(null)).isEmpty();
    assertThat(CartRules.productKey("  CART1  ")).isEqualTo("CART1");
    invalid(() -> CartRules.line(Map.of("productId", 1, "qty", 1)), CartRules.PRODUCT);
    invalid(() -> CartRules.line(Map.of("qty", 1)), CartRules.PRODUCT);
    invalid(() -> CartRules.line(Map.of("productId", "  ", "qty", 1)), CartRules.PRODUCT);
    invalid(() -> CartRules.line(Map.of("productId", "a".repeat(81), "qty", 1)), CartRules.PRODUCT);
    assertThat(CartRules.line(Map.of("productId", "a".repeat(80), "qty", 1)).productId())
        .hasSize(80);
    invalid(() -> CartRules.line(Map.of("productId", "CART1")), CartRules.QTY_WHOLE);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", "2")), CartRules.QTY_WHOLE);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", true)), CartRules.QTY_WHOLE);
    invalid(
        () -> CartRules.line(Map.of("productId", "CART1", "qty", new BigDecimal("1.50"))),
        CartRules.QTY_WHOLE);
    invalid(
        () -> CartRules.line(Map.of("productId", "CART1", "qty", Double.NaN)), CartRules.QTY_WHOLE);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", 1.5d)), CartRules.QTY_WHOLE);
    assertThat(CartRules.line(Map.of("productId", "CART1", "qty", 2.0d)).qty()).isEqualTo(2);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", 0.0d)), CartRules.QTY_RANGE);
    invalid(
        () -> CartRules.line(Map.of("productId", "CART1", "qty", new BigDecimal("100000000000"))),
        CartRules.QTY_RANGE);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", 0)), CartRules.QTY_RANGE);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", 100)), CartRules.QTY_RANGE);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", 0L)), CartRules.QTY_RANGE);
    invalid(() -> CartRules.line(Map.of("productId", "CART1", "qty", 100L)), CartRules.QTY_RANGE);

    UUID id = UUID.fromString("00000000-0000-4000-8000-00000000000a");
    assertThat(CartRules.pharmacies(List.of())).isEmpty();
    assertThat(CartRules.pharmacies(List.of("  " + id + "  ", id.toString()))).containsExactly(id);
    invalid(() -> CartRules.pharmacies(null), CartRules.CHOOSE);
    invalid(() -> CartRules.pharmacies("nope"), CartRules.CHOOSE);
    invalid(() -> CartRules.pharmacies(List.of(1)), CartRules.PHARMACY_INVALID);
    invalid(() -> CartRules.pharmacies(List.of("not-a-uuid")), CartRules.PHARMACY_INVALID);
    invalid(() -> CartRules.pharmacies(manyIds(21)), CartRules.TOO_MANY);

    assertThat(CartRules.coupon(" save-50 ")).isEqualTo("SAVE-50");
    invalid(() -> CartRules.coupon(null), CartRules.CODE_REQUIRED);
    invalid(() -> CartRules.coupon("  "), CartRules.CODE_REQUIRED);
    invalid(() -> CartRules.coupon("AB"), CartRules.CODE_INVALID);

    assertThat(CartRules.payment(" cod ")).isEqualTo("COD");
    assertThat(CartRules.payment("upi")).isEqualTo("UPI");
    invalid(() -> CartRules.payment(null), CartRules.PAYMENT_REQUIRED);
    invalid(() -> CartRules.payment(" "), CartRules.PAYMENT_REQUIRED);
    invalid(() -> CartRules.payment("wallet"), CartRules.PAYMENT);
    assertThat(CartRules.delivery("standard")).isEqualTo("STANDARD");
    assertThat(CartRules.delivery("instant")).isEqualTo("INSTANT");
    invalid(() -> CartRules.delivery(1), CartRules.DELIVERY_REQUIRED);
    invalid(() -> CartRules.delivery(""), CartRules.DELIVERY_REQUIRED);
    invalid(() -> CartRules.delivery("express"), CartRules.DELIVERY);
    assertThat(CartRules.upload("  " + LOW + "  ")).isEqualTo(LOW);
    invalid(() -> CartRules.upload(null), CartRules.UPLOAD);
    invalid(() -> CartRules.upload(1), CartRules.UPLOAD);
    invalid(() -> CartRules.upload("not-a-uuid"), CartRules.UPLOAD);
  }

  @Test
  void quoteUsesStoredPharmaciesWhenTheCustomerChoseThem() {
    assertThat(CartRules.quotePharmacies(List.of(LOW, HIGH), List.of(HIGH)))
        .containsExactly(LOW, HIGH);
    assertThat(CartRules.quotePharmacies(List.of(LOW), List.of())).containsExactly(LOW);
    assertThat(CartRules.quotePharmacies(List.of(LOW), List.of(HIGH))).containsExactly(HIGH);
    assertThat(CartRules.quotePharmacies(null, List.of(HIGH))).containsExactly(HIGH);
    assertThat(CartRules.quotePharmacies(List.of(), null)).isEmpty();
    assertThat(CartRules.quotePharmacies(List.of(), List.of())).isEmpty();
    assertThat(CartRules.quotePharmacies(List.of(), List.of(LOW))).containsExactly(LOW);
  }

  @Test
  void cheapestOfferWinsAndNamesFallBack() {
    assertThat(CartRules.pick(List.of())).isNull();
    CartRules.Offer only = offer(LOW, "10.00");
    assertThat(CartRules.pick(List.of(only))).isSameAs(only);
    CartRules.Offer cheap = offer(HIGH, "8.00");
    CartRules.Offer dear = offer(LOW, "9.00");
    assertThat(CartRules.pick(List.of(dear, cheap))).isSameAs(cheap);
    assertThat(CartRules.pick(List.of(cheap, dear))).isSameAs(cheap);
    CartRules.Offer lowTie = offer(LOW, "8.00");
    CartRules.Offer highTie = offer(HIGH, "8.00");
    assertThat(CartRules.pick(List.of(highTie, lowTie))).isSameAs(lowTie);
    assertThat(CartRules.pick(List.of(lowTie, highTie))).isSameAs(lowTie);
    assertThat(CartRules.compareOffers(dear, cheap)).isPositive();
    assertThat(CartRules.compareOffers(lowTie, highTie)).isNegative();
    assertThat(CartRules.lineTotal(new BigDecimal("90.00"), 2)).isEqualByComparingTo("180.00");
    assertThat(CartRules.lineTotal(new BigDecimal("10.005"), 1)).isEqualByComparingTo("10.01");
    assertThat(CartRules.money(null)).isNull();
    assertThat(CartRules.money(new BigDecimal("1.5"))).isEqualTo("1.50");
    assertThat(CartRules.applied(new BigDecimal("5.00"), false)).isEqualByComparingTo("0.00");
    assertThat(CartRules.applied(null, true)).isEqualByComparingTo("0.00");
    assertThat(CartRules.applied(new BigDecimal("5.5"), true)).isEqualByComparingTo("5.50");
    assertThat(CartRules.label("  Crocin  ", "Ignored", "ID")).isEqualTo("Crocin");
    assertThat(CartRules.label(null, "  Name  ", "ID")).isEqualTo("Name");
    assertThat(CartRules.label("  ", "Name", "ID")).isEqualTo("Name");
    assertThat(CartRules.label(null, null, "ID")).isEqualTo("ID");
    assertThat(CartRules.label(null, "  ", "ID")).isEqualTo("ID");
    assertThat(CartRules.image(null)).isNull();
    assertThat(CartRules.image(List.of())).isNull();
    assertThat(CartRules.image(Arrays.asList("  ", null, "https://cdn.example/a.png")))
        .isEqualTo("https://cdn.example/a.png");
    assertThat(CartRules.image(List.of(" ", ""))).isNull();
  }

  @Test
  void mergedQtyStopsAtNinetyNine() {
    assertThat(CartRules.merged(2, 2)).isEqualTo(4);
    assertThat(CartRules.merged(98, 5)).isEqualTo(99);
  }

  @Test
  void blockersAndPrescriptionStatus() {
    assertThat(CartRules.rxStatus("pending")).isEqualTo("PENDING_VERIFICATION");
    assertThat(CartRules.rxStatus("approved")).isEqualTo("VERIFIED");
    assertThat(CartRules.rxStatus("rejected")).isEqualTo("REJECTED");
    assertThat(CartRules.rxStatus("none")).isEqualTo("NOT_UPLOADED");
    assertThat(CartRules.prescriptionBlocks(false, "NOT_UPLOADED")).isFalse();
    assertThat(CartRules.prescriptionBlocks(true, "PENDING_VERIFICATION")).isFalse();
    assertThat(CartRules.prescriptionBlocks(true, "VERIFIED")).isFalse();
    assertThat(CartRules.prescriptionBlocks(true, "NOT_UPLOADED")).isTrue();
    assertThat(CartRules.blockers(true, false, false, false, false, true, null))
        .containsExactly("EMPTY_CART", "SELECT_ADDRESS", "PRESCRIPTION_REQUIRED");
    assertThat(
            CartRules.blockers(false, true, false, false, false, false, CartRules.NOT_SERVICEABLE))
        .containsExactly(
            "NOT_SERVICEABLE", "NO_STACK", "SELECT_PAYMENT_METHOD", "SELECT_DELIVERY_TYPE");
    assertThat(CartRules.blockers(false, true, true, true, true, false, null)).isEmpty();
  }

  @Test
  void availabilityNamesTheFirstReasonAndCheckoutRepeatsIt() {
    assertThat(CartRules.unavailable(true, false, false, false)).isEqualTo("NOT_SERVICEABLE");
    assertThat(CartRules.unavailable(true, true, false, false)).isEqualTo("PHARMACIES_PAUSED");
    assertThat(CartRules.unavailable(true, true, true, true)).isEqualTo("PHARMACY_CLOSED");
    assertThat(CartRules.unavailable(true, true, true, false)).isNull();
    assertThat(CartRules.unavailable(false, false, false, false)).isNull();
    assertThat(CartRules.refusal(List.of("NOT_SERVICEABLE", "NO_STACK"), "Blocked"))
        .isEqualTo("We don't deliver to this address yet");
    assertThat(CartRules.refusal(List.of("PHARMACIES_PAUSED"), "Blocked"))
        .isEqualTo("Pharmacies near you aren't taking orders right now");
    assertThat(CartRules.refusal(List.of("PHARMACY_CLOSED"), "Blocked"))
        .isEqualTo("The pharmacy is closed right now");
    assertThat(CartRules.refusal(List.of("NO_STACK"), "Blocked")).isEqualTo("Blocked");
  }

  private static CartRules.Offer offer(UUID pharmacyId, String price) {
    return new CartRules.Offer(pharmacyId, "Shop", new BigDecimal("12.00"), new BigDecimal(price));
  }

  private static List<String> manyIds(int count) {
    List<String> ids = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      ids.add(new UUID(0, i).toString());
    }
    return ids;
  }

  private static void invalid(Runnable call, String message) {
    assertThatThrownBy(call::run).isInstanceOf(CartRules.Invalid.class).hasMessage(message);
  }
}
