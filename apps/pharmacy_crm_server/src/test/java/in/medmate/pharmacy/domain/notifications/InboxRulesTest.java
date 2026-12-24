package in.medmate.pharmacy.domain.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InboxRulesTest {

  private static final UUID PHARMACY = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID ACCOUNT = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

  @Test
  void ownerSeesEveryTypeAndStaffFollowPermissions() {
    Principal owner = principal(AccountKind.PHARMACY_OWNER, List.of());
    Principal orders = principal(AccountKind.PHARMACY_STAFF, List.of("online-orders:read"));
    Principal stock = principal(AccountKind.PHARMACY_STAFF, List.of("inventory:read"));
    Principal none = principal(AccountKind.PHARMACY_STAFF, List.of());

    assertThat(InboxRules.member(owner)).isTrue();
    assertThat(InboxRules.visible(owner, InboxRules.ORDER_NEW)).isTrue();
    assertThat(InboxRules.visible(owner, InboxRules.SUPPORT_REPLY)).isTrue();
    assertThat(InboxRules.visible(owner, InboxRules.STOCK_LOW)).isTrue();
    assertThat(InboxRules.visible(owner, InboxRules.PAYOUT_BANK)).isTrue();
    assertThat(InboxRules.visible(orders, InboxRules.PAYOUT_BANK)).isFalse();

    assertThat(InboxRules.visible(orders, InboxRules.RIDER_ARRIVED)).isTrue();
    assertThat(InboxRules.visible(orders, InboxRules.SUPPORT_RESOLVED)).isFalse();
    assertThat(InboxRules.visible(orders, InboxRules.STOCK_OUT)).isFalse();

    assertThat(InboxRules.visible(stock, InboxRules.STOCK_EXPIRED)).isTrue();
    assertThat(InboxRules.visible(stock, InboxRules.STILL_LOOKING)).isFalse();

    assertThat(InboxRules.member(none)).isTrue();
    assertThat(InboxRules.visible(none, InboxRules.ORDER_NEW)).isFalse();
    assertThat(InboxRules.visible(owner, "other")).isFalse();
    assertThat(InboxRules.visible(owner, null)).isFalse();
  }

  @Test
  void rejectsUnsignedAndUnapprovedAccounts() {
    assertThat(InboxRules.member(null)).isFalse();
    Principal disabled =
        new Principal(
            ACCOUNT,
            AccountKind.PHARMACY_OWNER,
            PHARMACY,
            true,
            false,
            "approved",
            List.of(),
            List.of());
    Principal pending =
        new Principal(
            ACCOUNT,
            AccountKind.PHARMACY_OWNER,
            PHARMACY,
            false,
            false,
            "pending_admin",
            List.of(),
            List.of());
    Principal customer =
        new Principal(
            ACCOUNT, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of());
    assertThat(InboxRules.member(disabled)).isFalse();
    assertThat(InboxRules.member(pending)).isFalse();
    assertThat(InboxRules.member(customer)).isFalse();
    Principal rider =
        new Principal(
            ACCOUNT, AccountKind.RIDER, PHARMACY, false, false, "approved", List.of(), List.of());
    assertThat(InboxRules.member(rider)).isFalse();
    Principal noShop =
        new Principal(
            ACCOUNT,
            AccountKind.PHARMACY_OWNER,
            null,
            false,
            false,
            "approved",
            List.of(),
            List.of());
    assertThat(InboxRules.member(noShop)).isFalse();
    assertThat(InboxRules.visible(noShop, InboxRules.ORDER_NEW)).isFalse();
  }

  @Test
  void buildsHrefsAndStockCopy() {
    UUID id = UUID.fromString("00000000-0000-4000-8000-000000000010");
    assertThat(InboxRules.orderHref(id)).isEqualTo("/online-orders/" + id);
    assertThat(InboxRules.supportHref(id)).isEqualTo("/support/" + id);
    assertThat(InboxRules.stockHref("low")).isEqualTo("/inventory?filter=low");
    assertThat(InboxRules.stockBody(1, "product is low stock", "products are low stock"))
        .isEqualTo("1 product is low stock");
    assertThat(InboxRules.stockBody(3, "product is low stock", "products are low stock"))
        .isEqualTo("3 products are low stock");
    new InboxRules();
  }

  private static Principal principal(AccountKind kind, List<String> permissions) {
    return new Principal(ACCOUNT, kind, PHARMACY, false, false, "approved", permissions, List.of());
  }
}
