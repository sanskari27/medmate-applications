package in.medmate.pharmacy.domain.coupons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.coupons.CouponRules.Draft;
import in.medmate.pharmacy.domain.coupons.CouponRules.Invalid;
import in.medmate.pharmacy.domain.coupons.CouponRules.PreviewRequest;
import in.medmate.pharmacy.domain.coupons.CouponRules.Quote;
import in.medmate.pharmacy.domain.coupons.CouponRules.Snapshot;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CouponRulesTest {

  @Test
  void bannerSlotRoundTripsTheCouponId() {
    UUID id = UUID.fromString("b97e7da5-303e-4c5a-9658-115c91bd1d40");
    assertThat(CouponRules.bannerCoupon(CouponRules.slot(id))).isEqualTo(id);
    assertThat(CouponRules.bannerCoupon(null)).isNull();
    assertThat(CouponRules.bannerCoupon("logo")).isNull();
    assertThat(CouponRules.bannerCoupon("coupon-zzzz")).isNull();
    assertThat(CouponRules.bannerCoupon("coupon-" + "/".repeat(32))).isNull();
    assertThat(CouponRules.bannerCoupon("coupon-" + "g".repeat(32))).isNull();
  }

  private static final Instant NOW = Instant.parse("2026-06-01T10:00:00Z");
  private static final UUID PHARMACY = UUID.fromString("00000000-0000-4000-8000-0000000000b1");

  @Test
  void percentAbove100IsRejectedAnd100IsStored() {
    assertThat(CouponRules.create(body("discountValue", "100")).discountValue())
        .isEqualTo(new BigDecimal("100.00"));
    assertThat(CouponRules.create(body("discountValue", "10.500")).discountValue())
        .isEqualTo(new BigDecimal("10.50"));
    assertThat(
            CouponRules.create(body("discountType", "flat", "discountValue", "9999999999.99"))
                .discountValue())
        .isEqualTo(new BigDecimal("9999999999.99"));
    invalid(() -> CouponRules.create(body("discountValue", "100.01")), CouponRules.PERCENT);
    invalid(() -> CouponRules.create(body("discountValue", "101")), CouponRules.PERCENT);
    assertThat(
            CouponRules.create(body("discountType", "flat", "discountValue", "100.01"))
                .discountValue())
        .isEqualTo(new BigDecimal("100.01"));
  }

  @Test
  void percentIsCappedAndAFlatDiscountCannotExceedTheSubtotal() {
    Snapshot percent = snap("pct", "10.00", null, null, true, "all", List.of());
    Quote tenth = CouponRules.quote(percent, 0, 0, new BigDecimal("500"), null, NOW);
    assertThat(tenth.discount()).isEqualTo(new BigDecimal("50.00"));
    assertThat(tenth.payable()).isEqualTo(new BigDecimal("450.00"));
    assertThat(tenth.problem()).isNull();

    Snapshot capped = snap("pct", "10.00", "30.00", null, true, "all", List.of());
    Quote limited = CouponRules.quote(capped, 0, 0, new BigDecimal("500.00"), null, NOW);
    assertThat(limited.discount()).isEqualTo(new BigDecimal("30.00"));
    assertThat(limited.payable()).isEqualTo(new BigDecimal("470.00"));

    Snapshot atCap = snap("pct", "10.00", "50.00", null, true, "all", List.of());
    assertThat(CouponRules.quote(atCap, 0, 0, new BigDecimal("500"), null, NOW).discount())
        .isEqualTo(new BigDecimal("50.00"));

    Snapshot odd = snap("pct", "10.00", null, null, true, "all", List.of());
    Quote halfUp = CouponRules.quote(odd, 0, 0, new BigDecimal("10.05"), null, NOW);
    assertThat(halfUp.discount()).isEqualTo(new BigDecimal("1.01"));
    assertThat(halfUp.payable()).isEqualTo(new BigDecimal("9.04"));

    Snapshot flat = snap("flat", "40.00", null, null, true, "all", List.of());
    Quote even = CouponRules.quote(flat, 0, 0, new BigDecimal("80"), null, NOW);
    assertThat(even.discount()).isEqualTo(new BigDecimal("40.00"));
    assertThat(even.payable()).isEqualTo(new BigDecimal("40.00"));

    Snapshot tooBig = snap("flat", "100.00", null, null, true, "all", List.of());
    Quote cappedFlat = CouponRules.quote(tooBig, 0, 0, new BigDecimal("80.00"), PHARMACY, NOW);
    assertThat(cappedFlat.discount()).isEqualTo(new BigDecimal("80.00"));
    assertThat(cappedFlat.payable()).isEqualTo(new BigDecimal("0.00"));
    assertThat(CouponRules.money(null)).isNull();
    assertThat(CouponRules.money(new BigDecimal("10.5"))).isEqualTo("10.50");
  }

  @Test
  void quoteRejectsTheWindowTheScopeAndTheCaps() {
    Snapshot inactive = snap("pct", "10", null, "10", false, "all", List.of());
    assertThat(CouponRules.quote(inactive, 0, 0, new BigDecimal("5"), null, NOW).problem())
        .isEqualTo(CouponRules.NOT_ACTIVE);

    Instant later = NOW.plusSeconds(60);
    Snapshot waiting =
        snap("pct", "10", null, null, true, "all", List.of(), later, null, null, null);
    assertThat(CouponRules.blocked(waiting, NOW, null, 0, 0)).isEqualTo(CouponRules.NOT_STARTED);
    assertThat(CouponRules.blocked(waiting, later, null, 0, 0)).isNull();

    Snapshot open = snap("pct", "10", null, null, true, "all", List.of(), null, later, null, null);
    assertThat(CouponRules.blocked(open, NOW, null, 0, 0)).isNull();
    Snapshot ended = snap("pct", "10", null, null, true, "all", List.of(), null, NOW, null, null);
    assertThat(CouponRules.blocked(ended, NOW, null, 0, 0)).isEqualTo(CouponRules.EXPIRED);

    Snapshot selected = snap("pct", "10", null, null, true, "selected", List.of(PHARMACY));
    assertThat(CouponRules.blocked(selected, NOW, null, 0, 0))
        .isEqualTo(CouponRules.CHOOSE_PHARMACY);
    assertThat(CouponRules.blocked(selected, NOW, UUID.randomUUID(), 0, 0))
        .isEqualTo(CouponRules.NOT_HERE);
    assertThat(CouponRules.blocked(selected, NOW, PHARMACY, 0, 0)).isNull();

    Snapshot limited = snap("pct", "10", null, null, true, "all", List.of(), null, null, 2, null);
    assertThat(CouponRules.blocked(limited, NOW, null, 2, 0)).isEqualTo(CouponRules.USE_LIMIT);
    assertThat(CouponRules.blocked(limited, NOW, null, 1, 0)).isNull();

    Snapshot once = snap("pct", "10", null, null, true, "all", List.of(), null, null, null, 1);
    assertThat(CouponRules.blocked(once, NOW, null, 0, 1)).isEqualTo(CouponRules.ALREADY);
    assertThat(CouponRules.blocked(once, NOW, null, 0, 0)).isNull();

    Snapshot minimum = snap("pct", "10", null, "100.00", true, "all", List.of());
    assertThat(CouponRules.quote(minimum, 0, 0, new BigDecimal("99.99"), null, NOW).problem())
        .isEqualTo(CouponRules.BELOW_MIN);
    assertThat(CouponRules.quote(minimum, 0, 0, new BigDecimal("100"), null, NOW).problem())
        .isNull();
  }

  @Test
  void createStoresAnUppercaseCodeAndOptionalLimits() {
    UUID second = UUID.randomUUID();
    Draft draft =
        CouponRules.create(
            body(
                "code",
                " welcome-10 ",
                "title",
                "  Welcome  ",
                "maxDiscount",
                "15",
                "minOrder",
                "200.00",
                "startsAt",
                "2026-06-01T00:00:00Z",
                "endsAt",
                "2026-07-01T00:00:00Z",
                "maxRedemptions",
                " 2 ",
                "maxPerCustomer",
                "1",
                "pharmacyScope",
                "selected",
                "pharmacyIds",
                List.of(PHARMACY.toString(), PHARMACY.toString(), second.toString()),
                "active",
                false));
    assertThat(draft.code()).isEqualTo("WELCOME-10");
    assertThat(draft.title()).isEqualTo("Welcome");
    assertThat(draft.title()).hasSizeLessThanOrEqualTo(80);
    assertThat(draft.maxDiscount()).isEqualTo(new BigDecimal("15.00"));
    assertThat(draft.minOrder()).isEqualTo(new BigDecimal("200.00"));
    assertThat(draft.maxRedemptions()).isEqualTo(2);
    assertThat(draft.maxPerCustomer()).isEqualTo(1);
    assertThat(draft.pharmacyIds()).containsExactly(PHARMACY, second);
    assertThat(draft.active()).isFalse();
    assertThat(CouponRules.create(body("title", "t".repeat(80))).title()).hasSize(80);
    assertThat(CouponRules.create(body("code", "A1B2")).code()).isEqualTo("A1B2");
    assertThat(CouponRules.create(body("code", "A".repeat(20))).code()).hasSize(20);
    assertThat(CouponRules.create(body()).pharmacyScope()).isEqualTo("all");
    assertThat(CouponRules.create(body()).pharmacyIds()).isEmpty();
    assertThat(CouponRules.create(body()).active()).isTrue();
    assertThat(
            CouponRules.create(
                    body("pharmacyScope", "all", "pharmacyIds", List.of(PHARMACY.toString())))
                .pharmacyIds())
        .isEmpty();
  }

  @Test
  void optionalMoneyDatesAndLimitsClearOrFailOnTheirOwn() {
    invalid(() -> CouponRules.create(body("title", " ")), CouponRules.TITLE);
    invalid(() -> CouponRules.create(body("title", 1)), CouponRules.TITLE);
    invalid(() -> CouponRules.create(without("title")), CouponRules.TITLE);
    invalid(() -> CouponRules.create(body("title", "t".repeat(81))), CouponRules.TITLE_LONG);
    invalid(() -> CouponRules.create(without("code")), CouponRules.CODE_REQUIRED);
    invalid(() -> CouponRules.create(body("code", " ")), CouponRules.CODE_REQUIRED);
    invalid(() -> CouponRules.create(body("code", 10)), CouponRules.CODE_REQUIRED);
    invalid(() -> CouponRules.create(body("code", "AB")), CouponRules.CODE_INVALID);
    invalid(() -> CouponRules.create(body("code", "A".repeat(21))), CouponRules.CODE_INVALID);
    invalid(() -> CouponRules.create(without("discountType")), CouponRules.TYPE);
    invalid(() -> CouponRules.create(body("discountType", "percent")), CouponRules.TYPE);
    invalid(() -> CouponRules.create(body("discountType", 1)), CouponRules.TYPE);
    invalid(() -> CouponRules.create(without("discountValue")), CouponRules.VALUE);
    invalid(() -> CouponRules.create(body("discountValue", " ")), CouponRules.VALUE);
    invalid(() -> CouponRules.create(body("discountValue", "abc")), CouponRules.VALUE);
    invalid(() -> CouponRules.create(body("discountValue", "10.555")), CouponRules.VALUE);
    invalid(() -> CouponRules.create(body("discountValue", "-0.001")), CouponRules.VALUE);
    invalid(() -> CouponRules.create(body("discountValue", "10000000000")), CouponRules.VALUE);
    invalid(() -> CouponRules.create(body("discountValue", 10)), CouponRules.VALUE);
    invalid(() -> CouponRules.create(body("discountValue", "0")), CouponRules.VALUE_LOW);
    invalid(() -> CouponRules.create(body("discountValue", "-1.00")), CouponRules.VALUE_LOW);
    invalid(() -> CouponRules.create(body("maxDiscount", "abc")), CouponRules.MAX_INVALID);
    invalid(() -> CouponRules.create(body("maxDiscount", "0")), CouponRules.MAX_LOW);
    invalid(() -> CouponRules.create(body("maxDiscount", "10.555")), CouponRules.MAX_INVALID);
    invalid(
        () -> CouponRules.create(body("discountType", "flat", "maxDiscount", "abc")),
        CouponRules.MAX_ONLY);
    invalid(
        () -> CouponRules.create(body("discountType", "flat", "maxDiscount", "5")),
        CouponRules.MAX_ONLY);
    assertThat(CouponRules.create(body("maxDiscount", " ")).maxDiscount()).isNull();
    assertThat(CouponRules.create(body("maxDiscount", "")).maxDiscount()).isNull();
    invalid(() -> CouponRules.create(body("minOrder", "no")), CouponRules.MIN_INVALID);
    invalid(() -> CouponRules.create(body("minOrder", "0")), CouponRules.MIN_LOW);
    invalid(() -> CouponRules.create(body("minOrder", 1)), CouponRules.MIN_INVALID);
    assertThat(CouponRules.create(body("minOrder", " ")).minOrder()).isNull();
    invalid(() -> CouponRules.create(body("startsAt", "yesterday")), CouponRules.START);
    invalid(() -> CouponRules.create(body("startsAt", 1)), CouponRules.START);
    invalid(() -> CouponRules.create(body("endsAt", "tomorrow")), CouponRules.END);
    invalid(() -> CouponRules.create(body("endsAt", 1)), CouponRules.END);
    invalid(
        () ->
            CouponRules.create(
                body("startsAt", "2026-06-02T00:00:00Z", "endsAt", "2026-06-02T00:00:00Z")),
        CouponRules.END_AFTER);
    invalid(
        () ->
            CouponRules.create(
                body("startsAt", "2026-06-02T00:00:00Z", "endsAt", "2026-06-01T00:00:00Z")),
        CouponRules.END_AFTER);
    assertThat(CouponRules.create(body("startsAt", " ", "endsAt", "")).startsAt()).isNull();
    assertThat(CouponRules.create(body("startsAt", "2026-06-01T00:00:00Z")).endsAt()).isNull();
    assertThat(CouponRules.create(body("endsAt", "2026-07-01T00:00:00Z")).startsAt()).isNull();
    invalid(() -> CouponRules.create(body("maxRedemptions", "0")), CouponRules.USES);
    invalid(() -> CouponRules.create(body("maxRedemptions", "1000001")), CouponRules.USES);
    invalid(() -> CouponRules.create(body("maxRedemptions", "1.5")), CouponRules.USES);
    invalid(() -> CouponRules.create(body("maxRedemptions", 2)), CouponRules.USES);
    invalid(() -> CouponRules.create(body("maxPerCustomer", "-1")), CouponRules.EACH);
    assertThat(
            CouponRules.create(body("maxRedemptions", " ", "maxPerCustomer", "")).maxRedemptions())
        .isNull();
    assertThat(CouponRules.create(body("maxRedemptions", "1000000")).maxRedemptions())
        .isEqualTo(1_000_000);
    invalid(() -> CouponRules.create(body("pharmacyScope", "store")), CouponRules.SCOPE);
    invalid(() -> CouponRules.create(body("pharmacyScope", 1)), CouponRules.SCOPE);
    invalid(() -> CouponRules.create(body("pharmacyScope", "selected")), CouponRules.CHOOSE);
    invalid(
        () -> CouponRules.create(body("pharmacyScope", "selected", "pharmacyIds", List.of())),
        CouponRules.CHOOSE);
    invalid(() -> CouponRules.create(body("pharmacyIds", "no")), CouponRules.PHARMACY_INVALID);
    invalid(
        () -> CouponRules.create(body("pharmacyIds", List.of(1))), CouponRules.PHARMACY_INVALID);
    invalid(
        () -> CouponRules.create(body("pharmacyIds", List.of("not-a-uuid"))),
        CouponRules.PHARMACY_INVALID);
    invalid(
        () ->
            CouponRules.create(body("pharmacyScope", "all", "pharmacyIds", List.of("not-a-uuid"))),
        CouponRules.PHARMACY_INVALID);
    invalid(() -> CouponRules.create(body("active", "yes")), CouponRules.ACTIVE);
    assertThat(CouponRules.create(body("active", true)).active()).isTrue();
  }

  @Test
  void replaceKeepsAMissingCodeAndRefusesADifferentOne() {
    Draft kept = CouponRules.replace(base(), "WELCOME10");
    assertThat(kept.code()).isEqualTo("WELCOME10");
    assertThat(kept.active()).isTrue();
    assertThat(kept.maxDiscount()).isNull();
    assertThat(kept.pharmacyScope()).isEqualTo("all");
    Map<String, Object> nulled = base();
    nulled.put("code", null);
    assertThat(CouponRules.replace(nulled, "WELCOME10").code()).isEqualTo("WELCOME10");
    Map<String, Object> same = base();
    same.put("code", " welcome10 ");
    assertThat(CouponRules.replace(same, "WELCOME10").code()).isEqualTo("WELCOME10");
    invalid(
        () -> CouponRules.replace(body("code", "OTHER10"), "WELCOME10"), CouponRules.CODE_LOCKED);
    invalid(() -> CouponRules.replace(body("code", "no"), "WELCOME10"), CouponRules.CODE_LOCKED);
    invalid(() -> CouponRules.replace(body("code", 1), "WELCOME10"), CouponRules.CODE_LOCKED);
    invalid(() -> CouponRules.replace(body("code", " "), "WELCOME10"), CouponRules.CODE_LOCKED);
  }

  @Test
  void bannerTypeAndSize() {
    byte[] png = {(byte) 0x89, 0x50};
    assertThat(CouponRules.banner("image/png", png, true)).isEqualTo("image/png");
    assertThat(CouponRules.banner("image/jpg", png, true)).isEqualTo("image/jpeg");
    assertThat(CouponRules.banner(" Image/PNG ; charset=utf-8 ", png, false))
        .isEqualTo("image/png");
    assertThat(CouponRules.banner(null, null, false)).isNull();
    assertThat(CouponRules.banner("image/png", new byte[0], false)).isNull();
    invalid(() -> CouponRules.banner(null, null, true), CouponRules.BANNER_REQUIRED);
    invalid(() -> CouponRules.banner("image/png", new byte[0], true), CouponRules.BANNER_REQUIRED);
    invalid(() -> CouponRules.banner(null, png, true), CouponRules.BANNER_TYPE);
    invalid(() -> CouponRules.banner("image/gif", png, true), CouponRules.BANNER_TYPE);
    assertThat(CouponRules.banner("image/webp", new byte[CouponRules.BANNER_MAX], true))
        .isEqualTo("image/webp");
    invalid(
        () -> CouponRules.banner("image/png", new byte[CouponRules.BANNER_MAX + 1], true),
        CouponRules.BANNER_LARGE);
  }

  @Test
  void pagePreviewAndIdempotency() {
    assertThat(CouponRules.page(null, null).page()).isEqualTo(1);
    assertThat(CouponRules.page(null, null).size()).isEqualTo(25);
    assertThat(CouponRules.page(" 2 ", null).page()).isEqualTo(2);
    assertThat(CouponRules.page(null, " 10 ").size()).isEqualTo(10);
    assertThat(CouponRules.page("1", "100").size()).isEqualTo(100);
    invalid(() -> CouponRules.page("", "25"), CouponRules.PAGE);
    invalid(() -> CouponRules.page("0", "25"), CouponRules.PAGE);
    invalid(() -> CouponRules.page("1", "0"), CouponRules.PAGE);
    invalid(() -> CouponRules.page("1", "101"), CouponRules.PAGE);
    invalid(() -> CouponRules.page("no", "25"), CouponRules.PAGE);

    PreviewRequest request =
        CouponRules.preview(
            Map.of(
                "code", " welcome10 ", "orderTotal", "500.5", "pharmacyId", " " + PHARMACY + " "));
    assertThat(request.code()).isEqualTo("WELCOME10");
    assertThat(request.orderTotal()).isEqualTo(new BigDecimal("500.50"));
    assertThat(request.pharmacyId()).isEqualTo(PHARMACY);
    assertThat(CouponRules.preview(Map.of("code", "WELCOME10", "orderTotal", "1")).pharmacyId())
        .isNull();
    invalid(() -> CouponRules.preview(Map.of("orderTotal", "1")), CouponRules.CODE_REQUIRED);
    invalid(
        () -> CouponRules.preview(Map.of("code", "AB", "orderTotal", "1")),
        CouponRules.CODE_INVALID);
    invalid(() -> CouponRules.preview(Map.of("code", "WELCOME10")), CouponRules.TOTAL_INVALID);
    invalid(
        () -> CouponRules.preview(Map.of("code", "WELCOME10", "orderTotal", "0")),
        CouponRules.TOTAL_LOW);
    invalid(
        () -> CouponRules.preview(Map.of("code", "WELCOME10", "orderTotal", "-1")),
        CouponRules.TOTAL_LOW);
    invalid(
        () -> CouponRules.preview(Map.of("code", "WELCOME10", "orderTotal", "abc")),
        CouponRules.TOTAL_INVALID);
    invalid(
        () ->
            CouponRules.preview(Map.of("code", "WELCOME10", "orderTotal", "1", "pharmacyId", "no")),
        CouponRules.PHARMACY_INVALID);
    invalid(
        () ->
            CouponRules.preview(Map.of("code", "WELCOME10", "orderTotal", "1", "pharmacyId", " ")),
        CouponRules.PHARMACY_INVALID);
    invalid(
        () -> CouponRules.preview(Map.of("code", "WELCOME10", "orderTotal", "1", "pharmacyId", 1)),
        CouponRules.PHARMACY_INVALID);

    assertThat(CouponRules.lookupCode(" welcome10 ")).isEqualTo("WELCOME10");
    invalid(() -> CouponRules.lookupCode(null), CouponRules.CODE_REQUIRED);
    invalid(() -> CouponRules.lookupCode("  "), CouponRules.CODE_REQUIRED);
    assertThat(CouponRules.idempotency("  key  ")).isEqualTo("key");
    assertThat(CouponRules.idempotency("k".repeat(64))).hasSize(64);
    invalid(() -> CouponRules.idempotency(null), CouponRules.KEY_REQUIRED);
    invalid(() -> CouponRules.idempotency(" "), CouponRules.KEY_REQUIRED);
    invalid(() -> CouponRules.idempotency("k".repeat(65)), CouponRules.KEY_LONG);
    assertThat(CouponRules.slot(PHARMACY))
        .isEqualTo("coupon-" + PHARMACY.toString().replace("-", ""));
  }

  @Test
  void staffAndCustomers() {
    assertThat(CouponRules.manage(null)).isFalse();
    assertThat(CouponRules.manage(person(AccountKind.ADMIN, true, List.of()))).isFalse();
    assertThat(CouponRules.manage(person(AccountKind.ADMIN, false, List.of()))).isTrue();
    assertThat(CouponRules.manage(person(AccountKind.PLATFORM_STAFF, false, List.of("sales"))))
        .isTrue();
    assertThat(CouponRules.manage(person(AccountKind.PLATFORM_STAFF, false, List.of("finance"))))
        .isFalse();
    assertThat(CouponRules.manage(person(AccountKind.CUSTOMER, false, List.of()))).isFalse();
    assertThat(CouponRules.customer(null)).isFalse();
    assertThat(CouponRules.customer(person(AccountKind.CUSTOMER, true, List.of()))).isFalse();
    assertThat(CouponRules.customer(person(AccountKind.PHARMACY_OWNER, false, List.of())))
        .isFalse();
    assertThat(CouponRules.customer(person(AccountKind.CUSTOMER, false, List.of()))).isTrue();
  }

  @Test
  void linkIdentityAndTheRulesConstructor() throws Exception {
    CouponPharmacy.Key left = new CouponPharmacy.Key(PHARMACY, PHARMACY);
    CouponPharmacy.Key same = new CouponPharmacy.Key(PHARMACY, PHARMACY);
    CouponPharmacy.Key otherPharmacy = new CouponPharmacy.Key(PHARMACY, UUID.randomUUID());
    CouponPharmacy.Key otherCoupon = new CouponPharmacy.Key(UUID.randomUUID(), PHARMACY);
    CouponPharmacy.Key empty = new CouponPharmacy.Key();
    assertThat(left).isEqualTo(left);
    assertThat(left).isEqualTo(same);
    assertThat(left).hasSameHashCodeAs(same);
    assertThat(left).isNotEqualTo(otherPharmacy);
    assertThat(left).isNotEqualTo(otherCoupon);
    assertThat(left).isNotEqualTo("key");
    assertThat(empty).isEqualTo(new CouponPharmacy.Key());
    assertThat(empty.hashCode()).isEqualTo(new CouponPharmacy.Key().hashCode());
    CouponPharmacy link = CouponPharmacy.link(PHARMACY, PHARMACY);
    assertThat(link.getPharmacyId()).isEqualTo(PHARMACY);
    Constructor<?> rules = CouponRules.class.getDeclaredConstructor();
    rules.setAccessible(true);
    rules.newInstance();
    for (Class<?> type : List.of(Coupon.class, CouponPharmacy.class, CouponRedemption.class)) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      constructor.newInstance();
    }
    assertThat(new Invalid(CouponRules.TITLE).getMessage()).isEqualTo(CouponRules.TITLE);
  }

  private static Snapshot snap(
      String type,
      String value,
      String max,
      String min,
      boolean active,
      String scope,
      List<UUID> ids) {
    return snap(type, value, max, min, active, scope, ids, null, null, null, null);
  }

  private static Snapshot snap(
      String type,
      String value,
      String max,
      String min,
      boolean active,
      String scope,
      List<UUID> ids,
      Instant start,
      Instant end,
      Integer uses,
      Integer each) {
    return new Snapshot(
        type,
        new BigDecimal(value),
        max == null ? null : new BigDecimal(max),
        min == null ? null : new BigDecimal(min),
        start,
        end,
        uses,
        each,
        scope,
        active,
        ids);
  }

  private static Principal person(AccountKind kind, boolean disabled, List<String> subtypes) {
    return new Principal(UUID.randomUUID(), kind, null, disabled, false, null, List.of(), subtypes);
  }

  private static Map<String, Object> base() {
    Map<String, Object> fields = new HashMap<>();
    fields.put("title", "Welcome offer");
    fields.put("discountType", "pct");
    fields.put("discountValue", "10");
    return fields;
  }

  private static Map<String, Object> body(Object... pairs) {
    Map<String, Object> fields = new HashMap<>();
    fields.put("code", "welcome10");
    fields.put("title", "Welcome offer");
    fields.put("discountType", "pct");
    fields.put("discountValue", "10.00");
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

  private static void invalid(Runnable call, String message) {
    assertThatThrownBy(call::run).isInstanceOf(Invalid.class).hasMessage(message);
  }
}
