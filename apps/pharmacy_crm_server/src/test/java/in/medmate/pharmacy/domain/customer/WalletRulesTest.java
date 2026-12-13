package in.medmate.pharmacy.domain.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.customer.WalletRules.Link;
import in.medmate.pharmacy.domain.customer.WalletRules.Snapshot;
import java.math.BigDecimal;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WalletRulesTest {

  @Test
  void creditsAndCodes() {
    new WalletRules();
    assertThat(WalletRules.grant("order", 15)).isEqualTo(15);
    assertThat(WalletRules.grant("referral", 100)).isEqualTo(100);
    assertThatThrownBy(() -> WalletRules.grant("order", 16))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(WalletRules.GRANT);
    assertThatThrownBy(() -> WalletRules.grant("referral", 15))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> WalletRules.grant("payment", -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> WalletRules.grant(null, 15))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(WalletRules.code(new Random(1))).hasSize(8);
    assertThat(WalletRules.referral(" ab23cd45 ")).isEqualTo("AB23CD45");
    assertThat(WalletRules.referral(23_456_789)).hasSize(8);
    invalid(null);
    invalid("SHORT");
    invalid("AB23CD4I");
  }

  @Test
  void aCodeAttachesOnce() {
    UUID mine = UUID.fromString("11111111-1111-4111-8111-111111111111");
    UUID owner = UUID.fromString("22222222-2222-4222-8222-222222222222");
    Snapshot self = new Snapshot(mine, null);
    assertThat(WalletRules.judge(self, null, false)).isEqualTo(Link.MISSING);
    assertThat(WalletRules.judge(self, new Snapshot(mine, null), false)).isEqualTo(Link.OWN);
    assertThat(WalletRules.judge(new Snapshot(mine, owner), new Snapshot(owner, null), false))
        .isEqualTo(Link.ALREADY);
    assertThat(WalletRules.judge(self, new Snapshot(owner, null), true)).isEqualTo(Link.ORDERED);
    assertThat(WalletRules.judge(self, new Snapshot(owner, mine), false)).isEqualTo(Link.MUTUAL);
    assertThat(WalletRules.judge(self, new Snapshot(owner, null), false)).isEqualTo(Link.OK);
    assertThat(new BigDecimal("15")).isEqualByComparingTo("15");
  }

  private static void invalid(Object value) {
    assertThatThrownBy(() -> WalletRules.referral(value))
        .isInstanceOf(Invalid.class)
        .hasMessage(WalletRules.CODE);
  }
}
