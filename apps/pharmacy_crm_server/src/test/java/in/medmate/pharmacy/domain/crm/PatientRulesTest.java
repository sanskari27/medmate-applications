package in.medmate.pharmacy.domain.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.crm.PatientRules.Derived;
import in.medmate.pharmacy.domain.crm.PatientRules.Fact;
import in.medmate.pharmacy.domain.crm.PatientRules.Invalid;
import in.medmate.pharmacy.domain.crm.PatientRules.Profile;
import in.medmate.pharmacy.domain.crm.PatientRules.SaleHit;
import in.medmate.pharmacy.domain.crm.PatientRules.UdhaarBill;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PatientRulesTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final long DAY = 86_400_000L;

  @Test
  void includedNamesSkipWalkInAndKioskAndKeepOnlineCustomer() {
    assertThat(PatientRules.included(null)).isFalse();
    assertThat(PatientRules.included("  ")).isFalse();
    assertThat(PatientRules.included("Walk-in")).isFalse();
    assertThat(PatientRules.included("Walk - In")).isFalse();
    assertThat(PatientRules.included("Kiosk (self-order)")).isFalse();
    assertThat(PatientRules.included("walk-in")).isTrue();
    assertThat(PatientRules.included("Online customer")).isTrue();
    assertThat(PatientRules.included("Ada")).isTrue();
  }

  @Test
  void udhaarStopsAtTheCreditLimitAndOtherTendersDoNot() {
    PatientRules.allowUdhaar("cash", money("0.00"), money("0.00"), money("1000.00"));
    PatientRules.allowUdhaar("card", money("0.00"), money("0.00"), money("1000.00"));
    PatientRules.allowUdhaar("upi", money("0.00"), money("0.00"), money("1000.00"));
    PatientRules.allowUdhaar("cod", money("0.00"), money("0.00"), money("1000.00"));
    PatientRules.allowUdhaar("udhaar", money("40.00"), money("100.00"), money("60.00"));
    assertThatThrownBy(
            () ->
                PatientRules.allowUdhaar("udhaar", money("40.00"), money("100.00"), money("60.01")))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.LIMIT);
    assertThatThrownBy(
            () -> PatientRules.allowUdhaar("udhaar", money("0.00"), money("0.00"), money("0.01")))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.LIMIT);
  }

  @Test
  void pointsTiersAndOutstandingUseUdhaarSeparatelyFromPaidSpend() {
    assertThat(PatientRules.split("udhaar", money("40.00")).paid()).isEqualByComparingTo("0.00");
    assertThat(PatientRules.split("udhaar", money("40.00")).udhaar()).isEqualByComparingTo("40.00");
    assertThat(PatientRules.split("cash", money("40.00")).paid()).isEqualByComparingTo("40.00");
    assertThat(PatientRules.split("card", money("15.00")).udhaar()).isEqualByComparingTo("0.00");
    assertThat(PatientRules.split("cash", money("40.00"), money("10.00")).paid())
        .isEqualByComparingTo("10.00");
    assertThat(PatientRules.split("cash", money("40.00"), money("10.00")).udhaar())
        .isEqualByComparingTo("30.00");
    assertThat(PatientRules.split("cash", money("40.00"), money("-1.00")).paid())
        .isEqualByComparingTo("0.00");
    assertThat(PatientRules.split("cash", money("40.00"), money("50.00")).paid())
        .isEqualByComparingTo("40.00");
    assertThat(PatientRules.split("cash", money("40.00"), null).paid())
        .isEqualByComparingTo("40.00");
    assertThat(PatientRules.prescribed(null)).isFalse();
    assertThat(PatientRules.prescribed("  ")).isFalse();
    assertThat(PatientRules.prescribed("Dr Shah")).isTrue();

    assertThat(PatientRules.points(money("0.00"))).isZero();
    assertThat(PatientRules.points(money("99.99"))).isZero();
    assertThat(PatientRules.points(money("100.00"))).isEqualTo(1);
    assertThat(PatientRules.points(money("199.99"))).isEqualTo(1);
    assertThat(PatientRules.points(money("1199.99"))).isEqualTo(11);
    assertThat(PatientRules.tier(11)).isEqualTo("New");
    assertThat(PatientRules.points(money("1200.00"))).isEqualTo(12);
    assertThat(PatientRules.tier(12)).isEqualTo("Silver");
    assertThat(PatientRules.tier(49)).isEqualTo("Silver");
    assertThat(PatientRules.points(money("4999.99"))).isEqualTo(49);
    assertThat(PatientRules.points(money("5000.00"))).isEqualTo(50);
    assertThat(PatientRules.tier(50)).isEqualTo("Gold");
    assertThat(PatientRules.tier(119)).isEqualTo("Gold");
    assertThat(PatientRules.points(money("12000.00"))).isEqualTo(120);
    assertThat(PatientRules.tier(120)).isEqualTo("Platinum");

    assertThat(
            PatientRules.outstanding(
                money("100.00"), money("40.00"), money("10.00"), money("5.00")))
        .isEqualByComparingTo("45.00");
    assertThat(
            PatientRules.outstanding(money("10.00"), money("0.00"), money("0.00"), money("50.00")))
        .isEqualByComparingTo("0.00");
    assertThat(PatientRules.outstanding(money("0.00"), money("0.00"), money("0.00"), money("0.00")))
        .isEqualByComparingTo("0.00");
  }

  @Test
  void redemptionBurnsAtMostFiftyPointsAndRefusesAnEmptyBalance() {
    assertThatThrownBy(() -> PatientRules.burn(0, money("10.00")))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.NO_POINTS);
    assertThatThrownBy(() -> PatientRules.burn(0, money("0.00")))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.NO_POINTS);
    assertThatThrownBy(() -> PatientRules.burn(-1, money("10.00")))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.NO_POINTS);
    assertThatThrownBy(() -> PatientRules.burn(5, money("0.00")))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.NOTHING_OWED);
    assertThat(PatientRules.burn(80, money("10.00"))).isEqualTo(50);
    assertThat(PatientRules.burn(10, money("100.00"))).isEqualTo(10);
  }

  @Test
  void segmentsUseOutstandingChronicAndRfmBounds() {
    Derived only =
        derive(
            "9000000001",
            "Ada",
            2,
            "290.00",
            "290.00",
            0,
            "0.00",
            "0.00",
            "0.00",
            0,
            false,
            "290.00");
    assertThat(only.points()).isEqualTo(2);
    assertThat(only.tier()).isEqualTo("New");
    assertThat(only.segments()).containsExactly("high-value");
    assertThat(only.m()).isEqualTo(5);
    assertThat(only.outstanding()).isEqualByComparingTo("0.00");

    assertThat(score(0).r()).isEqualTo(5);
    assertThat(score(15).r()).isEqualTo(5);
    assertThat(score(16).r()).isEqualTo(4);
    assertThat(score(30).r()).isEqualTo(4);
    assertThat(score(31).r()).isEqualTo(3);
    assertThat(score(60).r()).isEqualTo(3);
    assertThat(score(61).r()).isEqualTo(2);
    assertThat(score(90).r()).isEqualTo(2);
    assertThat(score(91).r()).isEqualTo(1);

    assertThat(orders(1).f()).isEqualTo(1);
    assertThat(orders(2).f()).isEqualTo(2);
    assertThat(orders(3).f()).isEqualTo(3);
    assertThat(orders(4).f()).isEqualTo(3);
    assertThat(orders(5).f()).isEqualTo(4);
    assertThat(orders(7).f()).isEqualTo(4);
    assertThat(orders(8).f()).isEqualTo(5);

    assertThat(spent("0.00").m()).isEqualTo(1);
    assertThat(spent("79.99").m()).isEqualTo(1);
    assertThat(spent("80.00").m()).isEqualTo(2);
    assertThat(spent("179.99").m()).isEqualTo(2);
    assertThat(spent("180.00").m()).isEqualTo(3);
    assertThat(spent("349.99").m()).isEqualTo(3);
    assertThat(spent("350.00").m()).isEqualTo(4);
    assertThat(spent("599.99").m()).isEqualTo(4);
    assertThat(spent("600.00").m()).isEqualTo(5);
    assertThat(PatientRules.derive(base("1", "A", 1, "0.00", 0, false), money("0.00"), NOW).m())
        .isEqualTo(1);

    Derived owed =
        derive("9000000002", "Bea", 2, "10.00", "0.00", 0, "100.00", "40.00", "0.00", 0, false);
    assertThat(owed.segments()).contains("credit").doesNotContain("regular");
    assertThat(owed.points()).isZero();
    Derived cleared =
        derive("9000000003", "Cam", 2, "10.00", "0.00", 0, "100.00", "100.00", "0.00", 0, false);
    assertThat(cleared.segments()).doesNotContain("credit");

    assertThat(
            derive("9000000004", "Dee", 2, "1000.00", "0.00", 0, "10.00", "0.00", "0.00", 61, true)
                .segments())
        .containsExactly("high-value", "lapsed", "credit", "chronic");
    assertThat(
            derive("9000000005", "Eve", 2, "10.00", "0.00", 0, "0.00", "0.00", "0.00", 60, false)
                .segments())
        .doesNotContain("lapsed");
    assertThat(
            derive("9000000006", "Fay", 1, "10.00", "0.00", 0, "0.00", "0.00", "0.00", 61, false)
                .segments())
        .doesNotContain("lapsed");
    assertThat(
            derive("9000000007", "Gus", 1, "10.00", "0.00", 0, "0.00", "0.00", "0.00", 30, false)
                .segments())
        .containsExactly("new");
    assertThat(
            derive("9000000008", "Hal", 1, "10.00", "0.00", 0, "0.00", "0.00", "0.00", 31, false)
                .segments())
        .containsExactly("regular");
    assertThat(
            derive("9000000009", "Ivy", 1, "10.00", "0.00", 0, "0.00", "0.00", "0.00", 31, true)
                .segments())
        .containsExactly("regular", "chronic");

    Derived silver =
        derive("9000000010", "Jin", 2, "1200.00", "1200.00", 12, "0.00", "0.00", "0.00", 0, false);
    assertThat(silver.tier()).isEqualTo("Silver");
    assertThat(silver.availablePoints()).isZero();
  }

  @Test
  void summaryAgingRefillsAndCampaignSalesDoNotUseTodaysSegment() {
    Derived recent =
        derive("9000000001", "Ada", 2, "100.00", "100.00", 0, "0.00", "0.00", "0.00", 0, false);
    Derived lapsed =
        derive("9000000002", "Bea", 2, "10.00", "0.00", 0, "20.00", "0.00", "0.00", 61, true);
    Derived quiet =
        derive("9000000003", "Cam", 1, "10.00", "0.00", 0, "0.00", "0.00", "0.00", 40, false);
    var summary =
        PatientRules.summarize(
            List.of(recent, lapsed, quiet), 2, PatientRules.avgRating(List.of(5, 4)));
    assertThat(summary.named()).isEqualTo(3);
    assertThat(summary.repeat()).isEqualTo(2);
    assertThat(summary.chronic()).isEqualTo(1);
    assertThat(summary.active30()).isEqualTo(1);
    assertThat(summary.atRisk()).isEqualTo(1);
    Derived oldOnce =
        derive("9000000014", "Nia", 1, "10.00", "0.00", 0, "0.00", "0.00", "0.00", 61, false);
    assertThat(PatientRules.summarize(List.of(oldOnce), 0, null).atRisk()).isZero();
    assertThat(summary.refillsDue()).isEqualTo(2);
    assertThat(summary.avgRating()).isEqualByComparingTo("4.50");
    assertThat(PatientRules.avgRating(List.of())).isNull();
    assertThat(PatientRules.avgRating(List.of(1, 1, 2))).isEqualByComparingTo("1.33");
    assertThat(PatientRules.summarize(List.of(), 0, null).loyaltyPoints()).isZero();

    Instant future = NOW.plusMillis(DAY);
    Instant past = NOW.minusMillis(DAY);
    assertThat(
            PatientRules.refillsDue(
                List.of(
                    new PatientRules.ReminderMark("refill", future, null),
                    new PatientRules.ReminderMark("refill", NOW, null),
                    new PatientRules.ReminderMark("refill", past, null),
                    new PatientRules.ReminderMark("refill", future, NOW),
                    new PatientRules.ReminderMark("followup", future, null)),
                NOW))
        .isEqualTo(1);

    UdhaarBill oldBill =
        new UdhaarBill("9000000004", "A", NOW.minusMillis(61 * DAY), money("40.00"), money("0.00"));
    UdhaarBill newBill =
        new UdhaarBill("9000000004", "B", NOW.minusMillis(10 * DAY), money("20.00"), money("0.00"));
    UdhaarBill other =
        new UdhaarBill("9999999999", "C", NOW.minusMillis(90 * DAY), money("5.00"), money("0.00"));
    Derived owed =
        derive("9000000004", "Dee", 1, "10.00", "0.00", 0, "60.00", "0.00", "40.00", 10, false);
    Derived clearedBill =
        derive("9000000099", "Ned", 1, "10.00", "0.00", 0, "10.00", "0.00", "0.00", 10, false);
    var buckets =
        PatientRules.aging(
            List.of(recent, owed, lapsed, clearedBill),
            List.of(oldBill, newBill, other, overReturned()),
            NOW);
    assertThat(buckets).hasSize(3);
    assertThat(buckets.get(0).key()).isEqualTo("cur");
    assertThat(buckets.get(0).label()).isEqualTo("0\u201330 days");
    assertThat(buckets.get(1).key()).isEqualTo("d60");
    assertThat(buckets.get(2).key()).isEqualTo("d60p");
    assertThat(buckets.get(2).count()).isEqualTo(1);

    Derived mid =
        derive("9000000011", "Kay", 1, "10.00", "0.00", 0, "10.00", "0.00", "0.00", 0, false);
    Derived edge =
        derive("9000000012", "Lee", 1, "10.00", "0.00", 0, "10.00", "0.00", "0.00", 0, false);
    Derived far =
        derive("9000000013", "Mo", 1, "10.00", "0.00", 0, "10.00", "0.00", "0.00", 0, false);
    var spread =
        PatientRules.aging(
            List.of(mid, edge, far),
            List.of(
                bill("9000000011", 30),
                bill("9000000012", 31),
                bill("9000000012", 60),
                bill("9000000013", 61)),
            NOW);
    assertThat(spread.get(0).count()).isEqualTo(1);
    assertThat(spread.get(1).count()).isEqualTo(1);
    assertThat(spread.get(2).count()).isEqualTo(1);

    Instant runAt = NOW;
    SaleHit before = sale("9000000001", "S1", NOW.minusMillis(DAY), "40.00");
    SaleHit after = sale("9000000001", "S2", NOW, "60.00");
    SaleHit again = sale("9000000001", "S3", NOW.plusMillis(DAY), "15.00");
    SaleHit stranger = sale("9000000099", "S4", NOW, "80.00");
    var stored = new PatientRules.CampaignHit("c1", runAt, Set.of("9000000001"));
    var otherCampaign = new PatientRules.CampaignHit("c2", runAt, Set.of("9000000001"));
    var missed = new PatientRules.CampaignHit("c3", runAt, Set.of("9000000002"));
    assertThat(
            PatientRules.campaignSales(
                List.of(stored, otherCampaign, missed), List.of(before, after, again, stranger)))
        .isEqualByComparingTo("150.00");
    assertThat(PatientRules.campaignSales(List.of(), List.of(after))).isEqualByComparingTo("0.00");
  }

  @Test
  void directoryFilterSortPageAndCsv() {
    Derived ada =
        derive("9000000002", "Ada", 2, "50.00", "50.00", 0, "0.00", "0.00", "0.00", 0, false);
    Derived bea =
        derive("9000000001", "Bea", 5, "50.00", "50.00", 0, "10.00", "0.00", "0.00", 5, false);
    Derived cam =
        derive("9000000003", "Cam", 1, "10.00", "10.00", 0, "0.00", "0.00", "0.00", 1, false);
    List<Derived> rows = List.of(ada, bea, cam);
    assertThat(PatientRules.filter(rows, null, "all")).hasSize(3);
    assertThat(PatientRules.filter(rows, null, "  ")).hasSize(3);
    assertThat(
            PatientRules.filter(
                rows, null, null, null, "0", "no", null, null, null, null, null, null))
        .hasSize(3);
    assertThat(
            PatientRules.filter(
                rows, null, null, null, "false", null, null, null, null, null, null, null))
        .hasSize(3);
    assertThat(
            PatientRules.filter(
                rows, null, "all", "  ", "  ", "  ", null, null, null, null, null, null))
        .hasSize(3);
    assertThat(PatientRules.filter(rows, "  ", "all")).hasSize(3);
    assertThat(PatientRules.filter(rows, " ADA ", "all"))
        .extracting(Derived::phone)
        .containsExactly("9000000002");
    assertThat(PatientRules.filter(rows, "0001", "all"))
        .extracting(Derived::name)
        .containsExactly("Bea");
    assertThat(PatientRules.filter(rows, "zzz", "all")).isEmpty();
    assertThat(PatientRules.filter(rows, null, "credit"))
        .extracting(Derived::name)
        .containsExactly("Bea");
    assertThat(PatientRules.filter(rows, "ada", "credit")).isEmpty();
    Derived rx =
        new Derived(
            "9000000004",
            "Dia",
            3,
            1,
            money("80.00"),
            true,
            NOW,
            NOW,
            0,
            0,
            "gold",
            List.of("regular"),
            money("0.00"),
            2,
            money("0.00"),
            money("0.00"),
            money("0.00"),
            0,
            0,
            0,
            0,
            null,
            null,
            null,
            null,
            null,
            null,
            false,
            true);
    List<Derived> extra = List.of(ada, bea, cam, rx);
    assertThat(
            PatientRules.filter(
                extra,
                null,
                "regular,credit",
                "due",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null))
        .extracting(Derived::name)
        .containsExactly("Bea");
    assertThat(
            PatientRules.filter(
                extra, null, "all", "clear", "yes", "yes", "gold", "7", "10", "90", "2", "4"))
        .extracting(Derived::name)
        .containsExactly("Dia");
    assertThat(
            PatientRules.filter(
                extra, null, "all", "clear", "no", "no", null, null, null, null, null, null))
        .extracting(Derived::name)
        .containsExactly("Ada", "Cam");
    assertThatThrownBy(
            () ->
                PatientRules.filter(
                    extra, null, "vip", null, null, null, null, null, null, null, null, null))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                PatientRules.filter(
                    extra, null, "all", "owing", null, null, null, null, null, null, null, null))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                PatientRules.filter(
                    extra, null, "all", null, "maybe", null, null, null, null, null, null, null))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                PatientRules.filter(
                    extra, null, "all", null, null, null, null, "-1", null, null, null, null))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                PatientRules.filter(
                    extra, null, "all", null, null, null, null, "x", null, null, null, null))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                PatientRules.filter(
                    extra, null, "all", null, null, null, null, null, "-1", null, null, null))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                PatientRules.filter(
                    extra, null, "all", null, null, null, null, null, "x", null, null, null))
        .isInstanceOf(Invalid.class);
    assertThat(
            PatientRules.filter(
                extra, null, " ,regular", null, "1", "1", " ", " ", " ", " ", " ", " "))
        .extracting(Derived::name)
        .contains("Dia");
    assertThat(
            PatientRules.filter(
                extra,
                null,
                "credit,all",
                null,
                "true",
                "false",
                "silver",
                "1",
                "1000",
                "1",
                "10",
                "0"))
        .isEmpty();
    assertThat(
            PatientRules.filter(
                extra, null, "all", null, "false", "false", null, null, null, null, null, null))
        .isNotEmpty();
    assertThat(
            PatientRules.filter(
                extra, null, "all", null, null, null, "silver", null, null, null, null, null))
        .isEmpty();
    assertThat(
            PatientRules.filter(
                extra, null, "all", null, null, null, null, "0", null, null, null, null))
        .extracting(Derived::name)
        .contains("Ada");
    assertThat(
            PatientRules.filter(
                extra, null, "all", null, null, null, null, null, "1000", null, null, null))
        .isEmpty();
    assertThat(
            PatientRules.filter(
                extra, null, "all", null, null, null, null, null, null, "1", null, null))
        .isEmpty();
    assertThat(
            PatientRules.filter(
                extra, null, "all", null, null, null, null, null, null, null, "10", null))
        .isEmpty();
    assertThat(
            PatientRules.filter(
                extra, null, "all", null, null, null, null, null, null, null, null, "0"))
        .isEmpty();
    assertThat(
            PatientRules.filter(
                extra, null, "all", "due", null, null, null, null, null, null, null, null))
        .extracting(Derived::name)
        .contains("Bea");
    assertThat(
            PatientRules.filter(
                extra, null, "all", "clear", null, null, null, null, null, null, null, null))
        .extracting(Derived::name)
        .contains("Ada");

    assertThat(PatientRules.order(rows, "spent"))
        .extracting(Derived::phone)
        .containsExactly("9000000001", "9000000002", "9000000003");
    assertThat(PatientRules.order(rows, "orders"))
        .extracting(Derived::name)
        .containsExactly("Bea", "Ada", "Cam");
    assertThat(PatientRules.order(rows, "recent"))
        .extracting(Derived::name)
        .containsExactly("Ada", "Cam", "Bea");
    assertThat(PatientRules.slice(rows, 4, 1)).isEmpty();
    assertThat(PatientRules.slice(PatientRules.order(rows, "spent"), 1, 1)).hasSize(1);
    assertThat(PatientRules.slice(rows, 1, 2)).hasSize(2);

    assertThat(PatientRules.page(null, null)).isEqualTo(new PatientRules.Page(1, 25));
    assertThat(PatientRules.page("  ", " ")).isEqualTo(new PatientRules.Page(1, 25));
    assertThat(PatientRules.page(" 2 ", " 4 ")).isEqualTo(new PatientRules.Page(2, 4));
    assertThat(PatientRules.page("1", "100")).isEqualTo(new PatientRules.Page(1, 100));
    assertInvalidPage("0", "25");
    assertInvalidPage("1", "0");
    assertInvalidPage("1", "101");
    assertInvalidPage("x", "25");
    assertThat(PatientRules.query(null, null, null).sort()).isEqualTo("spent");
    assertThat(PatientRules.query("a", "  ", " ").segment()).isEqualTo("all");
    assertThat(PatientRules.query("a", " orders ", " credit "))
        .isEqualTo(new PatientRules.Query("a", "orders", "credit"));
    assertThat(PatientRules.query("a", "recent", "chronic").sort()).isEqualTo("recent");
    assertThatThrownBy(() -> PatientRules.query("a", "nope", "all"))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.SORT);
    assertThatThrownBy(() -> PatientRules.query("a", "spent", "nope"))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.FILTER);

    assertThat(PatientRules.csv(List.of()))
        .isEqualTo(
            "phone,name,orders,spent,units,lastAt,rx,points,tier,segments,creditOutstanding,daysSince\n");
    String csv =
        PatientRules.csv(
            List.of(
                derive(
                    "9000000001",
                    "A\"da",
                    1,
                    "10.00",
                    "10.00",
                    0,
                    "0.00",
                    "0.00",
                    "0.00",
                    0,
                    false)));
    assertThat(csv).contains("\"A\"\"da\"");
    assertThat(PatientRules.maxSpent(List.of())).isEqualByComparingTo("0.00");
    assertThat(PatientRules.maxSpent(List.of(factOf(ada), factOf(cam))))
        .isEqualByComparingTo("50.00");
  }

  @Test
  void writesCampaignsRemindersFeedbackAndProfile() {
    assertThatThrownBy(() -> PatientRules.idempotency(null))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.KEY_REQUIRED);
    assertThatThrownBy(() -> PatientRules.idempotency("  "))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.KEY_REQUIRED);
    assertThatThrownBy(() -> PatientRules.idempotency("k".repeat(65)))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.KEY_LONG);
    assertThat(PatientRules.idempotency("  key  ")).isEqualTo("key");
    assertThat(PatientRules.repaymentCode(1)).isEqualTo("CR-001");
    assertThat(PatientRules.repaymentCode(1000)).isEqualTo("CR-1000");

    var repayment =
        PatientRules.repayment(Map.of("amount", "10.500", "mode", "upi", "note", "  Counter "));
    assertThat(repayment.amount()).isEqualByComparingTo("10.50");
    assertThat(repayment.note()).isEqualTo("Counter");
    assertThat(PatientRules.repayment(Map.of("amount", "10", "mode", "cash")).note()).isNull();
    assertThat(
            PatientRules.repayment(Map.of("amount", "1.00", "mode", "card", "note", "  ")).note())
        .isNull();
    assertInvalidRepayment(null);
    assertInvalidRepayment(Map.of("amount", "0", "mode", "cash"));
    assertInvalidRepayment(Map.of("amount", "-1", "mode", "cash"));
    assertInvalidRepayment(Map.of("amount", "10.501", "mode", "cash"));
    assertInvalidRepayment(Map.of("amount", "  ", "mode", "cash"));
    assertInvalidRepayment(Map.of("amount", "nope", "mode", "cash"));
    assertInvalidRepayment(Map.of("amount", 10, "mode", "cash"));
    assertInvalidRepayment(Map.of("amount", "10.00", "mode", "cod"));
    assertInvalidRepayment(Map.of("amount", "10.00", "mode", "upi", "note", 1));
    assertInvalidRepayment(Map.of("amount", "10.00", "mode", 1));
    Map<String, Object> nullNote = new java.util.HashMap<>();
    nullNote.put("amount", "10.00");
    nullNote.put("mode", "cash");
    nullNote.put("note", null);
    assertThat(PatientRules.repayment(nullNote).note()).isNull();

    assertThat(PatientRules.repaymentLabel("cash", null)).isEqualTo("Repayment \u00b7 Cash");
    assertThat(PatientRules.repaymentLabel("upi", "  ")).isEqualTo("Repayment \u00b7 UPI");
    assertThat(PatientRules.repaymentLabel("card", "  note "))
        .isEqualTo("Repayment \u00b7 Card note");
    assertThatThrownBy(() -> PatientRules.repaymentLabel("cod", null))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.REPAYMENT);

    assertThat(PatientRules.reminder(Map.of("kind", "refill", "channel", "sms")).runAt()).isNull();
    assertThat(
            PatientRules.reminder(
                    Map.of("kind", "followup", "channel", "whatsapp", "runAt", NOW.toString()))
                .runAt())
        .isEqualTo(NOW);
    assertInvalidReminder(Map.of("kind", "nope", "channel", "sms"));
    assertInvalidReminder(Map.of("kind", "refill", "channel", "email"));
    assertInvalidReminder(Map.of("kind", "refill", "channel", "sms", "runAt", "  "));
    assertInvalidReminder(Map.of("kind", "refill", "channel", "sms", "runAt", "yesterday"));
    assertInvalidReminder(Map.of("kind", "refill", "channel", "sms", "runAt", 1));
    assertInvalidReminder(null);
    assertInvalidFeedback(null);
    assertInvalidCampaign(null);

    var feedback = PatientRules.feedback(Map.of("rating", 5, "comment", "  Quick "));
    assertThat(feedback.nps()).isNull();
    assertThat(feedback.comment()).isEqualTo("Quick");
    assertThat(PatientRules.feedback(Map.of("rating", 1, "nps", 0)).nps()).isZero();
    assertThat(PatientRules.feedback(Map.of("rating", 5, "nps", 10, "comment", "  ")).comment())
        .isNull();
    assertThat(PatientRules.feedback(new java.util.HashMap<>(Map.of("rating", 5))).nps()).isNull();
    Map<String, Object> nullNps = new java.util.HashMap<>();
    nullNps.put("rating", 5);
    nullNps.put("nps", null);
    assertThat(PatientRules.feedback(nullNps).nps()).isNull();
    assertInvalidFeedback(Map.of());
    assertInvalidFeedback(Map.of("rating", 0));
    assertInvalidFeedback(Map.of("rating", 6));
    assertInvalidFeedback(Map.of("rating", "5"));
    assertInvalidFeedback(Map.of("rating", 5, "nps", 11));
    assertInvalidFeedback(Map.of("rating", 5, "nps", -1));
    assertInvalidFeedback(Map.of("rating", 5, "comment", 1));

    var campaign =
        PatientRules.campaign(Map.of("segment", "all", "channel", "whatsapp", "message", "  Hi "));
    assertThat(campaign.message()).isEqualTo("Hi");
    assertThat(campaign.offerLabel()).isNull();
    assertThat(
            PatientRules.campaign(
                    Map.of(
                        "segment",
                        "chronic",
                        "channel",
                        "sms",
                        "message",
                        "Hi",
                        "offerLabel",
                        "  "))
                .offerLabel())
        .isNull();
    assertInvalidCampaign(Map.of("segment", "nope", "channel", "sms", "message", "Hi"));
    assertInvalidCampaign(Map.of("segment", "all", "channel", "sms", "message", "  "));
    assertInvalidCampaign(Map.of("segment", "all", "channel", "sms", "message", 1));
    assertInvalidCampaign(
        Map.of("segment", "all", "channel", "sms", "message", "Hi", "offerLabel", 1));
    assertThat(PatientRules.campaignName("all")).isEqualTo("All blast");
    assertThat(PatientRules.campaignName("chronic")).isEqualTo("Chronic care blast");
    assertThat(PatientRules.campaignName("high-value")).isEqualTo("High value blast");
    assertThat(PatientRules.campaignName("lapsed")).isEqualTo("Lapsed / at-risk blast");
    assertThat(PatientRules.campaignName("new")).isEqualTo("New blast");
    assertThat(PatientRules.campaignName("credit")).isEqualTo("On credit blast");
    assertThat(PatientRules.campaignName("regular")).isEqualTo("Regular blast");
    assertThatThrownBy(() -> PatientRules.campaignName("nope"))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.CAMPAIGN);

    Derived low =
        derive("9000000001", "Ada", 1, "10.00", "10.00", 0, "0.00", "0.00", "0.00", 0, false);
    Derived high =
        derive("9000000002", "Bea", 1, "1000.00", "1000.00", 0, "0.00", "0.00", "0.00", 0, true);
    assertThat(PatientRules.audience(List.of(low, high), "all"))
        .extracting(Derived::phone)
        .containsExactly("9000000002", "9000000001");
    assertThat(PatientRules.audience(List.of(low, high), "chronic"))
        .extracting(Derived::name)
        .containsExactly("Bea");
    assertThat(PatientRules.audience(List.of(low), "lapsed")).isEmpty();

    Profile current =
        new Profile(
            30,
            "Male",
            "O+",
            null,
            null,
            "asthma",
            "pollen",
            "morning",
            true,
            false,
            money("0.00"));
    assertThat(PatientRules.merge(current, Map.of())).isEqualTo(current);
    assertThat(
            PatientRules.merge(current, Map.of("age", 0, "gender", "Female", "chronic", true))
                .age())
        .isZero();
    Map<String, Object> cleared = new java.util.HashMap<>();
    cleared.put("age", null);
    cleared.put("gender", "  ");
    cleared.put("bloodGroup", null);
    cleared.put("conditions", "  ");
    cleared.put("allergies", " dust ");
    cleared.put("note", "");
    cleared.put("consent", false);
    cleared.put("chronic", "yes");
    Profile merged = PatientRules.merge(current, cleared);
    assertThat(merged.age()).isNull();
    assertThat(merged.gender()).isNull();
    assertThat(merged.bloodGroup()).isNull();
    assertThat(merged.conditions()).isNull();
    assertThat(merged.allergies()).isEqualTo("dust");
    assertThat(merged.note()).isNull();
    assertThat(merged.consent()).isFalse();
    assertThat(merged.chronic()).isFalse();
    assertThat(merged.dob()).isNull();
    assertThat(merged.creditLimit()).isEqualByComparingTo("0.00");
    assertThat(
            PatientRules.merge(current, Map.of("dob", " 1990-01-02 ", "address", "12 Road")).dob())
        .isEqualTo("1990-01-02");
    assertThat(PatientRules.merge(current, Map.of("address", " ")).address()).isNull();
    assertThat(PatientRules.merge(current, Map.of("creditLimit", "10")).creditLimit())
        .isEqualByComparingTo("10.00");
    assertThat(PatientRules.merge(current, Map.of("creditLimit", "")).creditLimit())
        .isEqualByComparingTo("0.00");
    HashMap<String, Object> blankLimit = new HashMap<>();
    blankLimit.put("creditLimit", null);
    assertThat(PatientRules.merge(current, blankLimit).creditLimit()).isEqualByComparingTo("0.00");
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("creditLimit", 1)))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("creditLimit", "nope")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("creditLimit", "1.001")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("creditLimit", "1000000000000.00")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("creditLimit", "-1")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, null)).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("age", -1)))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("age", 121)))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("age", "30")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("gender", "female")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("gender", 1)))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> PatientRules.merge(current, Map.of("note", 1)))
        .isInstanceOf(Invalid.class);
    assertThat(PatientRules.merge(current, Map.of("consent", "true")).consent()).isTrue();
    assertThat(PatientRules.merge(current, Map.of("bloodGroup", "  AB ")).bloodGroup())
        .isEqualTo("AB");
    assertThat(PatientRules.merge(current, Map.of("age", 120, "gender", "Other")).gender())
        .isEqualTo("Other");
    Map<String, Object> nullGender = new java.util.HashMap<>();
    nullGender.put("gender", null);
    assertThat(PatientRules.merge(current, nullGender).gender()).isNull();
  }

  @Test
  void analyticsPurchasesAndLedger() {
    assertThat(PatientRules.retention(0, 0)).isZero();
    assertThat(PatientRules.retention(1, 2)).isEqualTo(50);
    assertThat(PatientRules.retention(1, 3)).isEqualTo(33);
    assertThat(PatientRules.retention(2, 3)).isEqualTo(67);
    assertThat(PatientRules.averageLifetime(money("100.00"), 0)).isEqualByComparingTo("0.00");
    assertThat(PatientRules.averageLifetime(money("100.00"), 3)).isEqualByComparingTo("33.33");
    assertThat(PatientRules.averageLifetime(money("10.00"), 4)).isEqualByComparingTo("2.50");

    List<Derived> leaders = new ArrayList<>();
    for (int i = 0; i < 11; i++) {
      leaders.add(
          derive(
              "90000000%02d".formatted(i),
              "P" + i,
              1,
              i + ".00",
              "0.00",
              0,
              "0.00",
              "0.00",
              "0.00",
              0,
              false));
    }
    assertThat(PatientRules.leaders(leaders)).hasSize(10);
    assertThat(PatientRules.leaders(leaders.subList(0, 2))).hasSize(2);
    Derived tieA =
        derive("9000000002", "A", 1, "10.00", "10.00", 0, "0.00", "0.00", "0.00", 0, false);
    Derived tieB =
        derive("9000000001", "B", 1, "10.00", "10.00", 0, "0.00", "0.00", "0.00", 0, false);
    assertThat(PatientRules.leaders(List.of(tieA, tieB)))
        .extracting(Derived::phone)
        .containsExactly("9000000001", "9000000002");

    SaleHit early = sale("9000000001", "A-1", NOW.minusMillis(DAY), "10.00");
    SaleHit later = sale("9000000001", "B-2", NOW, "20.00");
    SaleHit same = sale("9000000001", "B-1", NOW, "5.00");
    assertThat(PatientRules.purchases(List.of(early, later, same)))
        .extracting(SaleHit::number)
        .containsExactly("B-2", "B-1", "A-1");

    var lines =
        PatientRules.ledger(
            List.of(new UdhaarBill("9000000001", "INV-2", NOW, money("40.00"), money("0.00"))),
            List.of(
                new PatientRules.RepaymentHit(NOW, "CR-002", "upi", "Counter", money("10.00")),
                new PatientRules.RepaymentHit(NOW, "CR-001", "cash", null, money("5.00"))),
            List.of(new PatientRules.RedemptionHit(NOW.plusMillis(1), "red-1", 2)));
    assertThat(lines)
        .extracting(PatientRules.LedgerLine::ref)
        .containsExactly("red-1", "CR-001", "CR-002", "INV-2");
    assertThat(lines.get(1).label()).isEqualTo("Repayment \u00b7 Cash");
    assertThat(lines.get(2).label()).isEqualTo("Repayment \u00b7 UPI Counter");
    assertThat(lines.get(3).kind()).isEqualTo("debit");
    assertThat(PatientRules.daysSince(NOW.minusMillis(15 * DAY), NOW)).isEqualTo(15);
    assertThat(PatientRules.money(money("1.005"))).isEqualTo("1.01");
  }

  @Test
  void patientSaleKeepsTheEarliestNameAndACampaignStoresItsAudience() {
    Patient patient = Patient.open(UUID.randomUUID(), "9000000001", "Later", "B", NOW);
    patient.addSale("Later", "B", NOW, 1, money("30.00"), money("30.00"), money("0.00"), false);
    patient.addSale(
        "Earlier",
        "A",
        NOW.minusMillis(DAY),
        2,
        money("10.00"),
        money("10.00"),
        money("0.00"),
        true);
    assertThat(patient.getName()).isEqualTo("Earlier");
    assertThat(patient.isRx()).isTrue();
    assertThat(patient.getOrders()).isEqualTo(2);
    assertThat(patient.getLastAt()).isEqualTo(NOW);
    patient.addSale(
        "Same", "0", patient.getFirstAt(), 1, money("1.00"), money("1.00"), money("0.00"), false);
    assertThat(patient.getName()).isEqualTo("Same");
    Instant first = patient.getFirstAt();
    patient.addSale("After", "Z", first, 1, money("1.00"), money("0.00"), money("1.00"), false);
    assertThat(patient.getName()).isEqualTo("Same");
    patient.addReturned(money("1.00"));
    patient.addRepaid(money("0.50"));
    patient.addRedeemed(1);
    assertThat(patient.outstanding()).isEqualByComparingTo("0.00");
    assertThat(patient.getPaidSpend()).isEqualByComparingTo("41.00");
    patient.profile(
        new Profile(
            40,
            "Male",
            "O+",
            "1990-01-02",
            "12 Road",
            null,
            null,
            "morning",
            true,
            true,
            money("0.00")));
    UUID account = UUID.randomUUID();
    patient.link(account);
    assertThat(patient.getCustomerAccountId()).isEqualTo(account);
    assertThat(patient.getNote()).isEqualTo("morning");
    assertThat(patient.isChronic()).isTrue();
    assertThat(patient.availablePoints())
        .isEqualTo(PatientRules.points(patient.getPaidSpend()) - 1);

    assertThat(new CrmCampaign().audience()).isEmpty();
    assertThat(
            CrmCampaign.create(
                    UUID.randomUUID(),
                    "All blast",
                    "all",
                    "sms",
                    "Hi",
                    null,
                    List.of(),
                    NOW,
                    "pending")
                .audience())
        .isEmpty();
    assertThat(
            CrmCampaign.create(
                    UUID.randomUUID(),
                    "All blast",
                    "all",
                    "sms",
                    "Hi",
                    null,
                    List.of("9000000002", "9000000001"),
                    NOW,
                    "pending")
                .audience())
        .containsExactly("9000000001", "9000000002");
    CreditRepaymentCounter counter = CreditRepaymentCounter.open(UUID.randomUUID());
    assertThat(counter.issue()).isEqualTo(1);
    assertThat(counter.issue()).isEqualTo(2);
    PatientExport export = PatientExport.create(UUID.randomUUID(), UUID.randomUUID(), NOW);
    assertThat(export.getExportedAt()).isEqualTo(NOW);
    assertThat(export.getActorAccountId()).isNotNull();
    PatientReminder reminder =
        PatientReminder.create(UUID.randomUUID(), "9000000001", "refill", "sms", NOW, "pending");
    assertThat(reminder.getSentAt()).isNull();
    assertThat(reminder.getStatus()).isEqualTo("pending");
    LoyaltyRedemption redemption =
        LoyaltyRedemption.create(UUID.randomUUID(), "9000000001", 4, NOW);
    assertThat(redemption.getPoints()).isEqualTo(4);
    assertThat(new Patient().getPhone()).isNull();
    assertThat(new PatientSale().getNumber()).isNull();
    assertThat(new PatientUdhaar().getReturned()).isNull();
    assertThat(new CreditRepayment().getCode()).isNull();
    assertThat(new CreditRepaymentCounter().issue()).isEqualTo(1);
    assertThat(new PatientReminder().getSentAt()).isNull();
    assertThat(new LoyaltyRedemption().getPoints()).isZero();
    assertThat(new PatientFeedback().getComment()).isNull();
    assertThat(new PatientExport().getActorAccountId()).isNull();
  }

  private static void assertInvalidPage(String page, String size) {
    assertThatThrownBy(() -> PatientRules.page(page, size))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.PAGE);
  }

  private static void assertInvalidRepayment(Map<String, Object> fields) {
    assertThatThrownBy(() -> PatientRules.repayment(fields))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.REPAYMENT);
  }

  private static void assertInvalidReminder(Map<String, Object> fields) {
    assertThatThrownBy(() -> PatientRules.reminder(fields))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.REMINDER);
  }

  private static void assertInvalidFeedback(Map<String, Object> fields) {
    assertThatThrownBy(() -> PatientRules.feedback(fields))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.FEEDBACK);
  }

  private static void assertInvalidCampaign(Map<String, Object> fields) {
    assertThatThrownBy(() -> PatientRules.campaign(fields))
        .isInstanceOf(Invalid.class)
        .hasMessage(PatientRules.CAMPAIGN);
  }

  private static Derived score(long days) {
    return PatientRules.derive(
        base("9000000001", "Ada", 1, "10.00", days, false), money("1000.00"), NOW);
  }

  private static Derived orders(int count) {
    return PatientRules.derive(
        base("9000000001", "Ada", count, "10.00", 0, false), money("1000.00"), NOW);
  }

  private static Derived spent(String amount) {
    return PatientRules.derive(
        base("9000000001", "Ada", 1, amount, 0, false), money("1000.00"), NOW);
  }

  private static Derived derive(
      String phone,
      String name,
      int orders,
      String spent,
      String paid,
      int redeemed,
      String given,
      String returned,
      String repaid,
      long days,
      boolean chronic) {
    Fact fact =
        new Fact(
            phone,
            name,
            orders,
            1,
            money(spent),
            money(paid),
            false,
            NOW.minusMillis(days * DAY),
            NOW.minusMillis(days * DAY),
            money(given),
            money(returned),
            money(repaid),
            redeemed,
            null,
            null,
            null,
            null,
            null,
            null,
            false,
            chronic);
    return PatientRules.derive(fact, money("1000.00"), NOW);
  }

  private static Derived derive(
      String phone,
      String name,
      int orders,
      String spent,
      String paid,
      int redeemed,
      String given,
      String returned,
      String repaid,
      long days,
      boolean chronic,
      String max) {
    Fact fact =
        new Fact(
            phone,
            name,
            orders,
            1,
            money(spent),
            money(paid),
            false,
            NOW.minusMillis(days * DAY),
            NOW.minusMillis(days * DAY),
            money(given),
            money(returned),
            money(repaid),
            redeemed,
            null,
            null,
            null,
            null,
            null,
            null,
            false,
            chronic);
    return PatientRules.derive(fact, money(max), NOW);
  }

  private static Fact base(
      String phone, String name, int orders, String spent, long days, boolean chronic) {
    Instant last = NOW.minusMillis(days * DAY);
    return new Fact(
        phone,
        name,
        orders,
        1,
        money(spent),
        money("0.00"),
        false,
        last,
        last,
        money("0.00"),
        money("0.00"),
        money("0.00"),
        0,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        chronic);
  }

  private static Fact factOf(Derived row) {
    return new Fact(
        row.phone(),
        row.name(),
        row.orders(),
        row.units(),
        row.spent(),
        money("0.00"),
        row.rx(),
        row.firstAt(),
        row.lastAt(),
        row.given(),
        money("0.00"),
        row.repaid(),
        0,
        row.age(),
        row.gender(),
        row.bloodGroup(),
        row.conditions(),
        row.allergies(),
        row.note(),
        row.consent(),
        row.chronic());
  }

  private static UdhaarBill bill(String phone, long days) {
    return new UdhaarBill(
        phone, "N" + days, NOW.minusMillis(days * DAY), money("10.00"), money("0.00"));
  }

  private static UdhaarBill overReturned() {
    return new UdhaarBill(
        "9000000099", "X", NOW.minusMillis(5 * DAY), money("10.00"), money("12.00"));
  }

  private static SaleHit sale(String phone, String number, Instant soldAt, String payable) {
    return new SaleHit(phone, number, soldAt, money(payable), "cash", 1);
  }

  private static BigDecimal money(String value) {
    return new BigDecimal(value);
  }
}
