package in.medmate.pharmacy.application.orders;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AdminOrderAccessTest {

  @Test
  void deskAndReviewFollowTheAccountKind() {
    assertThat(AdminOrderService.desk(null)).isFalse();
    assertThat(AdminOrderService.reviewer(null)).isFalse();
    Principal disabled =
        new Principal(
            UUID.randomUUID(), AccountKind.ADMIN, null, true, false, null, List.of(), List.of());
    assertThat(AdminOrderService.desk(disabled)).isFalse();
    assertThat(AdminOrderService.reviewer(disabled)).isFalse();
    Principal admin =
        new Principal(
            UUID.randomUUID(), AccountKind.ADMIN, null, false, false, null, List.of(), List.of());
    assertThat(AdminOrderService.desk(admin)).isTrue();
    assertThat(AdminOrderService.reviewer(admin)).isTrue();
    Principal pharmacist = staff("pharmacist");
    Principal support = staff("support");
    Principal clerk = staff("clerk");
    assertThat(AdminOrderService.desk(pharmacist)).isTrue();
    assertThat(AdminOrderService.desk(support)).isTrue();
    assertThat(AdminOrderService.desk(clerk)).isFalse();
    assertThat(AdminOrderService.reviewer(pharmacist)).isTrue();
    assertThat(AdminOrderService.reviewer(support)).isFalse();
  }

  private static Principal staff(String subtype) {
    return new Principal(
        UUID.randomUUID(),
        AccountKind.PLATFORM_STAFF,
        null,
        false,
        false,
        null,
        List.of(),
        List.of(subtype));
  }
}
