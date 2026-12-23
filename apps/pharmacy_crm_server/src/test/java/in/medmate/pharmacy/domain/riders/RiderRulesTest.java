package in.medmate.pharmacy.domain.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.riders.RiderRules.Conflict;
import in.medmate.pharmacy.domain.riders.RiderRules.Denied;
import in.medmate.pharmacy.domain.riders.RiderRules.Invalid;
import in.medmate.pharmacy.domain.riders.RiderRules.Limited;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RiderRulesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

  @Test
  void constructs() {
    assertThat(new RiderRules()).isNotNull();
  }

  @Test
  void onlineOnlyWhenApprovedAndNotBusy() {
    assertThat(RiderRules.online("approved", false, true)).isTrue();
    assertThat(RiderRules.online("approved", false, false)).isFalse();
    assertThatThrownBy(() -> RiderRules.online("pending", false, true))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.NOT_APPROVED);
    assertThatThrownBy(() -> RiderRules.online(null, false, true))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.NOT_APPROVED);
    assertThat(RiderRules.online("approved", true, true)).isTrue();
    assertThatThrownBy(() -> RiderRules.online("approved", true, false))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.RIDE);
  }

  @Test
  void cashoutMovesFromRequestedToPaidOrRejected() {
    assertThat(RiderRules.cashout("requested", " PAID ")).isEqualTo("paid");
    assertThat(RiderRules.cashout("requested", "Rejected")).isEqualTo("rejected");
    assertThatThrownBy(() -> RiderRules.cashout("paid", "rejected"))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.CASHOUT_WAITING);
    assertThatThrownBy(() -> RiderRules.cashout("rejected", "paid"))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.CASHOUT_WAITING);
    assertThatThrownBy(() -> RiderRules.cashout(null, "paid"))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.CASHOUT_WAITING);
    assertThatThrownBy(() -> RiderRules.cashout("requested", " "))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.DECISION);
    assertThatThrownBy(() -> RiderRules.cashout("requested", null))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.DECISION);
    assertThatThrownBy(() -> RiderRules.cashout("requested", "hold"))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.DECISION);
  }

  @Test
  void accessPresenceAndPing() throws Exception {
    UUID id = UUID.randomUUID();
    RiderRules.rider(new Principal(id, AccountKind.RIDER, null), RiderRules.RIDER_ACCESS);
    assertThatThrownBy(() -> RiderRules.rider(null, RiderRules.RIDER_ACCESS))
        .isInstanceOf(Denied.class);
    assertThatThrownBy(
            () ->
                RiderRules.rider(
                    new Principal(
                        id, AccountKind.RIDER, null, true, false, null, List.of(), List.of()),
                    RiderRules.RIDER_ACCESS))
        .isInstanceOf(Denied.class);
    assertThatThrownBy(
            () ->
                RiderRules.rider(
                    new Principal(id, AccountKind.CUSTOMER, null), RiderRules.RIDER_ACCOUNT))
        .isInstanceOf(Denied.class)
        .hasMessage(RiderRules.RIDER_ACCOUNT);
    RiderRules.compliance(new Principal(id, AccountKind.ADMIN, null));
    RiderRules.compliance(
        new Principal(
            id,
            AccountKind.PLATFORM_STAFF,
            null,
            false,
            false,
            null,
            List.of(),
            List.of("compliance")));
    assertThatThrownBy(() -> RiderRules.compliance(new Principal(id, AccountKind.RIDER, null)))
        .isInstanceOf(Denied.class)
        .hasMessage(RiderRules.COMPLIANCE);
    assertThatThrownBy(
            () ->
                RiderRules.compliance(
                    new Principal(
                        id, AccountKind.ADMIN, null, true, false, null, List.of(), List.of())))
        .isInstanceOf(Denied.class);
    assertThat(RiderRules.presence(JSON.readTree("{\"online\":true}"))).isTrue();
    assertThat(RiderRules.presence(JSON.readTree("{\"online\":false}"))).isFalse();
    assertThatThrownBy(() -> RiderRules.presence(null)).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.presence(JSON.readTree("[]"))).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.presence(JSON.readTree("{}"))).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.presence(JSON.readTree("{\"online\":null}")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.presence(JSON.readTree("{\"online\":\"yes\"}")))
        .isInstanceOf(Invalid.class);
    RiderRules.ping(true, true);
    assertThatThrownBy(() -> RiderRules.ping(false, true))
        .isInstanceOf(Denied.class)
        .hasMessage(RiderRules.NOT_APPROVED);
    assertThatThrownBy(() -> RiderRules.ping(true, false))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.GO_ONLINE);
  }

  @Test
  void locationIdleAndGap() throws Exception {
    RiderRules.Fix fix =
        RiderRules.location(JSON.readTree("{\"latitude\":12.97,\"longitude\":77.59}"));
    assertThat(fix.latitude()).isEqualTo(12.97);
    assertThat(fix.accuracy()).isNull();
    RiderRules.Fix full =
        RiderRules.location(
            JSON.readTree(
                "{\"latitude\":0,\"longitude\":0,\"accuracy\":0,\"speed\":60,\"heading\":360}"));
    assertThat(full.heading()).isEqualTo(360);
    assertThatThrownBy(() -> RiderRules.location(null)).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.location(JSON.readTree("[]"))).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.location(JSON.readTree("{\"latitude\":1}")))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.LAT_REQUIRED);
    assertThatThrownBy(() -> RiderRules.location(JSON.readTree("{\"longitude\":1}")))
        .hasMessage(RiderRules.LAT_REQUIRED);
    assertThatThrownBy(
            () -> RiderRules.location(JSON.readTree("{\"latitude\":null,\"longitude\":1}")))
        .hasMessage(RiderRules.LAT_REQUIRED);
    assertThatThrownBy(
            () -> RiderRules.location(JSON.readTree("{\"latitude\":\"x\",\"longitude\":0}")))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.LAT_INVALID);
    assertThatThrownBy(
            () -> RiderRules.location(JSON.readTree("{\"latitude\":0,\"longitude\":\"x\"}")))
        .hasMessage(RiderRules.LAT_INVALID);
    RiderRules.Fix optionalNull =
        RiderRules.location(JSON.readTree("{\"latitude\":0,\"longitude\":0,\"accuracy\":null}"));
    assertThat(optionalNull.accuracy()).isNull();
    assertThatThrownBy(
            () -> RiderRules.location(JSON.readTree("{\"latitude\":91,\"longitude\":0}")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () -> RiderRules.location(JSON.readTree("{\"latitude\":-91,\"longitude\":0}")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () -> RiderRules.location(JSON.readTree("{\"latitude\":0,\"longitude\":181}")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () -> RiderRules.location(JSON.readTree("{\"latitude\":0,\"longitude\":-181}")))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                RiderRules.location(
                    JSON.readTree("{\"latitude\":0,\"longitude\":0,\"accuracy\":-1}")))
        .hasMessage(RiderRules.ACCURACY);
    assertThatThrownBy(
            () ->
                RiderRules.location(
                    JSON.readTree("{\"latitude\":0,\"longitude\":0,\"accuracy\":\"x\"}")))
        .hasMessage(RiderRules.ACCURACY);
    assertThatThrownBy(
            () ->
                RiderRules.location(JSON.readTree("{\"latitude\":0,\"longitude\":0,\"speed\":61}")))
        .hasMessage(RiderRules.SPEED);
    assertThatThrownBy(
            () ->
                RiderRules.location(
                    JSON.readTree("{\"latitude\":0,\"longitude\":0,\"heading\":361}")))
        .hasMessage(RiderRules.HEADING);
    RiderRules.gap(null, NOW);
    RiderRules.gap(NOW.minusSeconds(2), NOW);
    assertThatThrownBy(() -> RiderRules.gap(NOW.minusSeconds(1), NOW))
        .isInstanceOf(Limited.class)
        .hasMessage(RiderRules.TOO_SOON);
    assertThat(RiderRules.idle(null, NOW)).isTrue();
    assertThat(RiderRules.idle(NOW.minusSeconds(181), NOW)).isTrue();
    assertThat(RiderRules.idle(NOW.minusSeconds(180), NOW)).isFalse();
    assertThat(RiderRules.idle(NOW.minusSeconds(179), NOW)).isFalse();
  }

  @Test
  void slotPageStatusReviewAndNotice() throws Exception {
    assertThat(RiderRules.slot(" PAN ")).isEqualTo("pan");
    assertThatThrownBy(() -> RiderRules.slot(null)).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.slot("licence")).isInstanceOf(Invalid.class);
    assertThat(RiderRules.page(null, " ").page()).isEqualTo(1);
    assertThat(RiderRules.page("2", "100").size()).isEqualTo(100);
    assertThatThrownBy(() -> RiderRules.page("0", "25")).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.page("1", "101")).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.page("no", "25")).isInstanceOf(Invalid.class);
    assertThat(RiderRules.listStatus(null)).isNull();
    assertThat(RiderRules.listStatus(" ")).isNull();
    assertThat(RiderRules.listStatus(" ALL ")).isNull();
    assertThat(RiderRules.listStatus("Pending")).isEqualTo("pending");
    assertThat(RiderRules.listStatus("approved")).isEqualTo("approved");
    assertThat(RiderRules.listStatus("rejected")).isEqualTo("rejected");
    assertThat(RiderRules.listStatus("incomplete")).isEqualTo("incomplete");
    assertThatThrownBy(() -> RiderRules.listStatus("open")).isInstanceOf(Invalid.class);
    RiderRules.Decision approved = RiderRules.review("pending", " APPROVE ", "  ");
    assertThat(approved.reject()).isFalse();
    assertThat(approved.comment()).isNull();
    RiderRules.Decision again = RiderRules.review("rejected", "approve", " ok ");
    assertThat(again.comment()).isEqualTo("ok");
    RiderRules.Decision rejected = RiderRules.review("approved", "reject", " blurry ");
    assertThat(rejected.reject()).isTrue();
    assertThat(rejected.comment()).isEqualTo("blurry");
    assertThat(RiderRules.review("rejected", "reject", "again").comment()).isEqualTo("again");
    assertThatThrownBy(() -> RiderRules.review("incomplete", "approve", null))
        .isInstanceOf(Conflict.class)
        .hasMessage(RiderRules.NOT_WAITING);
    assertThatThrownBy(() -> RiderRules.review(null, "reject", "no")).isInstanceOf(Conflict.class);
    assertThatThrownBy(() -> RiderRules.review("approved", "approve", null))
        .isInstanceOf(Conflict.class);
    assertThatThrownBy(() -> RiderRules.review("pending", "nope", null))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.DECISION);
    assertThatThrownBy(() -> RiderRules.review("pending", null, null))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.DECISION);
    assertThatThrownBy(() -> RiderRules.review("rejected", "nope", null))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.DECISION);
    assertThatThrownBy(() -> RiderRules.review("approved", "nope", null))
        .isInstanceOf(Conflict.class);
    assertThatThrownBy(() -> RiderRules.review("pending", "reject", " "))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.COMMENT_REQUIRED);
    assertThatThrownBy(() -> RiderRules.review("pending", "reject", null))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.review("pending", "reject", "x".repeat(2001)))
        .isInstanceOf(Invalid.class)
        .hasMessage(RiderRules.COMMENT_LONG);
    assertThatThrownBy(() -> RiderRules.review("pending", "approve", "x".repeat(2001)))
        .isInstanceOf(Invalid.class);
    assertThat(RiderRules.notice(false, null).title()).isEqualTo(RiderRules.APPROVED_TITLE);
    assertThat(RiderRules.notice(false, null).body()).isEqualTo(RiderRules.APPROVED_BODY);
    assertThat(RiderRules.notice(true, "fix it").body()).isEqualTo("fix it");
    assertThat(RiderRules.rupees(-20)).isEqualTo("-20.00");
    assertThat(RiderRules.text(null, "decision")).isNull();
    assertThat(RiderRules.text(JSON.createObjectNode().put("decision", "paid"), "missing"))
        .isNull();
    assertThat(RiderRules.text(JSON.readTree("{\"decision\":null}"), "decision")).isNull();
    assertThat(RiderRules.text(JSON.readTree("{\"decision\":\"paid\"}"), "decision"))
        .isEqualTo("paid");
  }

  @Test
  void ratesWalletAndPayout() throws Exception {
    RiderRules.Work empty = RiderRules.rates(JSON.readTree("{\"dailyBonuses\":[]}"));
    assertThat(empty.perOrderRupees()).isNull();
    assertThat(empty.perKmRupees()).isNull();
    assertThat(empty.dailyBonuses()).isEmpty();
    RiderRules.Work rates =
        RiderRules.rates(
            JSON.readTree(
                """
                {"perOrderRupees":"20.00","perKmRupees":0,"dailyBonuses":[
                  {"orderCount":"8","bonusRupees":"10.00"},
                  {"orderCount":5,"bonusRupees":50}
                ]}
                """));
    assertThat(rates.dailyBonuses()).extracting(RiderRules.Stage::orderCount).containsExactly(5, 8);
    assertThatThrownBy(() -> RiderRules.rates(null)).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("null"))).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("{\"dailyBonuses\":[1]}")))
        .hasMessage(RiderRules.ORDER_COUNT);
    assertThatThrownBy(
            () ->
                RiderRules.rates(
                    JSON.readTree("{\"dailyBonuses\":[{\"orderCount\":null,\"bonusRupees\":1}]}")))
        .hasMessage(RiderRules.ORDER_COUNT);
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("[]"))).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("{}"))).hasMessage(RiderRules.STAGES);
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("{\"dailyBonuses\":null}")))
        .hasMessage(RiderRules.STAGES);
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("{\"dailyBonuses\":{}}")))
        .hasMessage(RiderRules.STAGES);
    String many =
        "["
            + " {\"orderCount\":1,\"bonusRupees\":0},".repeat(20)
            + "{\"orderCount\":21,\"bonusRupees\":0}]";
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("{\"dailyBonuses\":" + many + "}")))
        .hasMessage(RiderRules.STAGE_LIMIT);
    assertThatThrownBy(() -> RiderRules.rates(JSON.readTree("{\"dailyBonuses\":[null]}")))
        .hasMessage(RiderRules.ORDER_COUNT);
    assertThatThrownBy(
            () -> RiderRules.rates(JSON.readTree("{\"dailyBonuses\":[{\"bonusRupees\":1}]}")))
        .hasMessage(RiderRules.ORDER_COUNT);
    assertThatThrownBy(
            () ->
                RiderRules.rates(
                    JSON.readTree(
                        "{\"dailyBonuses\":[{\"orderCount\":1,\"bonusRupees\":1},{\"orderCount\":1,\"bonusRupees\":1}]}")))
        .hasMessage(RiderRules.ORDER_COUNT);
    assertThatThrownBy(
            () ->
                RiderRules.rates(
                    JSON.readTree("{\"dailyBonuses\":[{\"orderCount\":1,\"bonusRupees\":-1}]}")))
        .hasMessage(RiderRules.BONUS);
    assertThatThrownBy(
            () ->
                RiderRules.rates(
                    JSON.readTree("{\"perOrderRupees\":\"20.50\",\"dailyBonuses\":[]}")))
        .hasMessage(RiderRules.RATE_RANGE);
    assertThatThrownBy(
            () -> RiderRules.rates(JSON.readTree("{\"perOrderRupees\":true,\"dailyBonuses\":[]}")))
        .hasMessage(RiderRules.RATE_RANGE);
    assertThatThrownBy(
            () ->
                RiderRules.rates(JSON.readTree("{\"perOrderRupees\":\"no\",\"dailyBonuses\":[]}")))
        .hasMessage(RiderRules.RATE_RANGE);
    assertThatThrownBy(
            () ->
                RiderRules.rates(
                    JSON.readTree(
                        "{\"perOrderRupees\":\"99999999999999999999\",\"dailyBonuses\":[]}")))
        .hasMessage(RiderRules.RATE_RANGE);
    assertThatThrownBy(
            () -> RiderRules.rates(JSON.readTree("{\"perKmRupees\":100001,\"dailyBonuses\":[]}")))
        .hasMessage(RiderRules.RATE_RANGE);
    assertThat(RiderRules.cashoutAmount(null, 35, BigDecimal.ZERO)).isEqualTo(35);
    assertThat(RiderRules.cashoutAmount(null, 35, new BigDecimal("10.50"))).isEqualTo(24);
    assertThatThrownBy(() -> RiderRules.cashoutAmount(null, 35, new BigDecimal("35")))
        .hasMessage(RiderRules.CASH_HELD);
    assertThatThrownBy(
            () -> RiderRules.cashoutAmount(JSON.readTree("{\"amount\":30}"), 35, BigDecimal.TEN))
        .hasMessage(RiderRules.CASH_HELD);
    assertThat(
            RiderRules.deposit(
                JSON.readTree("{\"amount\":\"10.50\"}"), BigDecimal.TEN.add(BigDecimal.ONE)))
        .isEqualByComparingTo("10.50");
    for (String amount : new String[] {"\"\"", "0", "-1", "1.234", "\"x\""}) {
      assertThatThrownBy(
              () ->
                  RiderRules.deposit(JSON.readTree("{\"amount\":" + amount + "}"), BigDecimal.TEN))
          .hasMessage(RiderRules.AMOUNT);
    }
    assertThatThrownBy(() -> RiderRules.deposit(null, BigDecimal.TEN))
        .hasMessage(RiderRules.AMOUNT);
    assertThatThrownBy(
            () -> RiderRules.deposit(JSON.readTree("{\"amount\":\"10.01\"}"), BigDecimal.TEN))
        .hasMessage(RiderRules.DEPOSIT_HIGH);
    assertThat(RiderRules.cashoutAmount(JSON.readTree("null"), 35, BigDecimal.ZERO)).isEqualTo(35);
    assertThat(RiderRules.cashoutAmount(JSON.readTree("{}"), 35, BigDecimal.ZERO)).isEqualTo(35);
    assertThat(RiderRules.cashoutAmount(JSON.readTree("{\"amount\":null}"), 35, BigDecimal.ZERO))
        .isEqualTo(35);
    assertThat(
            RiderRules.cashoutAmount(JSON.readTree("{\"amount\":\"20.00\"}"), 35, BigDecimal.ZERO))
        .isEqualTo(20);
    assertThatThrownBy(
            () -> RiderRules.cashoutAmount(JSON.readTree("{\"amount\":1}"), 0, BigDecimal.ZERO))
        .hasMessage(RiderRules.WALLET_ZERO);
    assertThatThrownBy(
            () -> RiderRules.cashoutAmount(JSON.readTree("{\"amount\":0}"), 35, BigDecimal.ZERO))
        .hasMessage(RiderRules.AMOUNT);
    assertThatThrownBy(
            () ->
                RiderRules.cashoutAmount(
                    JSON.readTree("{\"amount\":\"20.50\"}"), 35, BigDecimal.ZERO))
        .hasMessage(RiderRules.AMOUNT);
    assertThatThrownBy(
            () -> RiderRules.cashoutAmount(JSON.readTree("{\"amount\":36}"), 35, BigDecimal.ZERO))
        .hasMessage(RiderRules.AMOUNT_HIGH);
    RiderRules.payoutReady("bank", true, "Asha Rao", "123456789", "HDFC0001234", null);
    RiderRules.payoutReady("upi", true, null, null, null, "asha@okaxis");
    assertThatThrownBy(
            () ->
                RiderRules.payoutReady("bank", false, "Asha Rao", "123456789", "HDFC0001234", null))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    assertThatThrownBy(
            () -> RiderRules.payoutReady("bank", true, " ", "123456789", "HDFC0001234", null))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    assertThatThrownBy(
            () -> RiderRules.payoutReady("bank", true, null, "123456789", "HDFC0001234", null))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    assertThatThrownBy(
            () -> RiderRules.payoutReady("bank", true, "Asha Rao", "", "HDFC0001234", null))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    assertThatThrownBy(
            () -> RiderRules.payoutReady("bank", true, "Asha Rao", "123456789", "", null))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    assertThatThrownBy(
            () -> RiderRules.payoutReady("bank", true, "Asha Rao", null, "HDFC0001234", null))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    assertThatThrownBy(() -> RiderRules.payoutReady("upi", true, null, null, null, " "))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    assertThatThrownBy(() -> RiderRules.payoutReady(null, true, null, null, null, null))
        .hasMessage(RiderRules.PAYOUT_SAVE);
  }
}
