package in.medmate.pharmacy.domain.offers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.offers.OfferRules.Draft;
import in.medmate.pharmacy.domain.offers.OfferRules.Invalid;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OfferRulesTest {

  @Test
  void createStoresAnUppercaseLabelAndIgnoresActive() {
    Draft draft = OfferRules.create(body("active", false, "target", "med-a"));
    assertThat(draft.title()).isEqualTo("Monsoon Health Sale");
    assertThat(draft.coupon()).isEqualTo("NAMMA25");
    assertThat(draft.type()).isEqualTo("pct");
    assertThat(draft.value()).isEqualTo(new BigDecimal("10.00"));
    assertThat(draft.scope()).isEqualTo("all");
    assertThat(draft.productId()).isNull();
    assertThat(draft.active()).isTrue();

    Draft product =
        OfferRules.create(
            body("scope", "product", "target", " med-a ", "type", "flat", "value", "150.00"));
    assertThat(product.scope()).isEqualTo("product");
    assertThat(product.productId()).isEqualTo("med-a");
    assertThat(product.type()).isEqualTo("flat");
    assertThat(product.value()).isEqualTo(new BigDecimal("150.00"));
    assertThat(OfferRules.create(without("scope")).scope()).isEqualTo("all");
    assertThat(OfferRules.create(body("scope", null)).scope()).isEqualTo("all");
    assertThat(OfferRules.create(body("scope", "all", "title", "  Sale  ")).title())
        .isEqualTo("Sale");
    assertThat(OfferRules.create(body("title", "t".repeat(160))).title()).hasSize(160);
    assertThat(OfferRules.create(body("value", " 10.5 ")).value())
        .isEqualTo(new BigDecimal("10.50"));
    assertThat(OfferRules.create(body("value", "10.500")).value())
        .isEqualTo(new BigDecimal("10.50"));
    assertThat(OfferRules.create(body("value", "100")).value()).isEqualTo(new BigDecimal("100.00"));
    assertThat(OfferRules.create(body("type", "flat", "value", "9999999999.99")).value())
        .isEqualTo(new BigDecimal("9999999999.99"));
    assertThat(OfferRules.money(new BigDecimal("10.5"))).isEqualTo("10.50");
    assertThat(OfferRules.formatCode(1)).isEqualTo("OFR-001");
    assertThat(OfferRules.formatCode(999)).isEqualTo("OFR-999");
    assertThat(OfferRules.formatCode(1000)).isEqualTo("OFR-1000");
  }

  @Test
  void percentAbove100AndBlankMoneyAreRejected() {
    assertInvalid(() -> OfferRules.create(body("value", "100.01")), OfferRules.PERCENT);
    assertInvalid(() -> OfferRules.create(body("value", "101")), OfferRules.PERCENT);
    assertInvalid(
        () -> OfferRules.create(body("type", "flat", "value", "0")), OfferRules.VALUE_LOW);
    assertInvalid(() -> OfferRules.create(body("value", "-1.00")), OfferRules.VALUE_LOW);
    assertInvalid(() -> OfferRules.create(body("value", "0.00")), OfferRules.VALUE_LOW);
    assertInvalid(() -> OfferRules.create(body("value", "10.555")), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(body("value", "-0.001")), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(body("value", "10000000000")), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(body("value", "abc")), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(body("value", "")), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(body("value", "  ")), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(body("value", null)), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(body("value", 10)), OfferRules.VALUE);
    assertInvalid(() -> OfferRules.create(without("value")), OfferRules.VALUE);
  }

  @Test
  void eachFieldKeepsItsOwnSentence() {
    assertInvalid(() -> OfferRules.create(without("title")), OfferRules.TITLE);
    assertInvalid(() -> OfferRules.create(body("title", "  ")), OfferRules.TITLE);
    assertInvalid(() -> OfferRules.create(body("title", 1)), OfferRules.TITLE);
    assertInvalid(() -> OfferRules.create(body("title", "t".repeat(161))), OfferRules.TITLE_LONG);
    assertInvalid(() -> OfferRules.create(without("code")), OfferRules.COUPON);
    assertInvalid(() -> OfferRules.create(body("code", " ")), OfferRules.COUPON);
    assertInvalid(() -> OfferRules.create(body("code", 25)), OfferRules.COUPON);
    assertInvalid(() -> OfferRules.create(without("type")), OfferRules.TYPE);
    assertInvalid(() -> OfferRules.create(body("type", null)), OfferRules.TYPE);
    assertInvalid(() -> OfferRules.create(body("type", "percent")), OfferRules.TYPE);
    assertInvalid(() -> OfferRules.create(body("type", 1)), OfferRules.TYPE);
    assertInvalid(() -> OfferRules.create(body("scope", "store")), OfferRules.SCOPE);
    assertInvalid(() -> OfferRules.create(body("scope", 1)), OfferRules.SCOPE);
    assertInvalid(() -> OfferRules.create(body("scope", "product")), OfferRules.PRODUCT);
    assertInvalid(
        () -> OfferRules.create(body("scope", "product", "target", " ")), OfferRules.PRODUCT);
    assertInvalid(
        () -> OfferRules.create(body("scope", "product", "target", 1)), OfferRules.PRODUCT);
    assertInvalid(
        () -> OfferRules.create(body("scope", "product", "target", null)), OfferRules.PRODUCT);
  }

  @Test
  void updateKeepsOmittedFieldsAndRechecksPercent() {
    Draft current = current();
    Draft same = OfferRules.update(new HashMap<>(), current);
    assertThat(same).isEqualTo(current);

    Map<String, Object> titleNull = new HashMap<>();
    titleNull.put("title", null);
    assertThat(OfferRules.update(titleNull, current).title()).isEqualTo("Monsoon Health Sale");

    Map<String, Object> patch = new HashMap<>();
    patch.put("title", " Winter Sale ");
    patch.put("code", " winter10 ");
    patch.put("type", "flat");
    patch.put("value", "12.5");
    patch.put("scope", "all");
    patch.put("target", "med-b");
    patch.put("active", false);
    Draft updated = OfferRules.update(patch, current);
    assertThat(updated.title()).isEqualTo("Winter Sale");
    assertThat(updated.coupon()).isEqualTo("WINTER10");
    assertThat(updated.type()).isEqualTo("flat");
    assertThat(updated.value()).isEqualTo(new BigDecimal("12.50"));
    assertThat(updated.scope()).isEqualTo("all");
    assertThat(updated.productId()).isNull();
    assertThat(updated.active()).isFalse();

    Map<String, Object> target = new HashMap<>();
    target.put("target", " med-b ");
    assertThat(OfferRules.update(target, current).productId()).isEqualTo("med-b");
    Map<String, Object> active = new HashMap<>();
    active.put("active", true);
    assertThat(OfferRules.update(active, current).active()).isTrue();
    Map<String, Object> paused = new HashMap<>();
    paused.put("active", null);
    assertThat(OfferRules.update(paused, current).active()).isTrue();

    Draft expensive = new Draft("T", "C", "flat", new BigDecimal("150.00"), "all", null, true);
    Map<String, Object> kind = new HashMap<>();
    kind.put("type", "pct");
    assertInvalid(() -> OfferRules.update(kind, expensive), OfferRules.PERCENT);
    Map<String, Object> over = new HashMap<>();
    over.put("value", "100.01");
    assertInvalid(() -> OfferRules.update(over, current), OfferRules.PERCENT);
    Map<String, Object> status = new HashMap<>();
    status.put("active", "false");
    assertInvalid(() -> OfferRules.update(status, current), OfferRules.STATUS);

    Draft open = new Draft("T", "C", "pct", new BigDecimal("10.00"), "all", null, false);
    assertThat(OfferRules.update(new HashMap<>(), open).productId()).isNull();
    assertThat(OfferRules.update(new HashMap<>(), open).active()).isFalse();
    Map<String, Object> toProduct = new HashMap<>();
    toProduct.put("scope", "product");
    assertInvalid(() -> OfferRules.update(toProduct, open), OfferRules.PRODUCT);
    Map<String, Object> cleared = new HashMap<>();
    cleared.put("scope", "product");
    cleared.put("target", "med-a");
    assertThat(OfferRules.update(cleared, open).productId()).isEqualTo("med-a");
    assertThat(OfferRules.update(cleared, open).active()).isFalse();
  }

  @Test
  void itemCountFollowsScope() {
    Set<String> present = Set.of("med-a", "med-b");
    assertThat(OfferRules.itemCount("all", null, present)).isEqualTo(2);
    assertThat(OfferRules.itemCount("all", "med-a", Set.of())).isZero();
    assertThat(OfferRules.itemCount("product", "med-a", present)).isEqualTo(1);
    assertThat(OfferRules.itemCount("product", "gone", present)).isZero();
    assertThat(OfferRules.itemCount("product", null, present)).isZero();
  }

  @Test
  void rulesCanBeConstructed() throws Exception {
    Constructor<?> constructor = OfferRules.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
    assertThat(new OfferRules.Invalid(OfferRules.TITLE).getMessage()).isEqualTo(OfferRules.TITLE);
  }

  private static Draft current() {
    return new Draft(
        "Monsoon Health Sale", "NAMMA25", "pct", new BigDecimal("10.00"), "product", "med-a", true);
  }

  private static Map<String, Object> body(Object... pairs) {
    Map<String, Object> fields = new HashMap<>();
    fields.put("title", "Monsoon Health Sale");
    fields.put("code", " namma25 ");
    fields.put("type", "pct");
    fields.put("value", "10.00");
    fields.put("scope", "all");
    for (int i = 0; i < pairs.length; i += 2) {
      fields.put((String) pairs[i], pairs[i + 1]);
    }
    return fields;
  }

  private static Map<String, Object> without(String key) {
    Map<String, Object> fields = body();
    fields.remove(key);
    return fields;
  }

  private static void assertInvalid(Runnable call, String message) {
    assertThatThrownBy(call::run).isInstanceOf(Invalid.class).hasMessage(message);
  }

  @Test
  void csvQuotesOfferRows() {
    assertThat(OfferRules.csv(java.util.List.of()))
        .isEqualTo("title,code,type,value,scope,target,status\n");
    assertThat(
            OfferRules.csv(
                java.util.List.of(
                    new OfferRules.OfferCsvRow(
                        "Monsoon \"Sale\"", "OFR-1", "pct", "10.00", "all", null, true),
                    new OfferRules.OfferCsvRow(
                        "Winter", "OFR-2", "pct", "5.00", "all", null, false))))
        .contains("\"Monsoon \"\"Sale\"\"\"")
        .contains("active")
        .contains("paused");
  }
}
