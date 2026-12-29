package in.medmate.pharmacy.domain.identity;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StaffRightTest {

  /** The matrix of docs/admin-portal/README.md, for the routes that exist. R read, P, A act. */
  private static final String MATRIX =
      """
      right              | finance support sales compliance pharmacist admin
      orders             | R       RA      -     R          R          RA
      applications       | -       -       -     A          -          A
      applications-final | -       -       -     -          -          A
      pharmacies         | R       R       R     R          R          R
      pharmacy-tax       | R       -       -     R          -          R
      pharmacy-trading   | R       -       -     R          -          R
      pharmacy-lock      | -       -       -     P          -          A
      riders             | -       -       -     A          -          A
      rider-bank         | RA      -       -     R          -          RA
      rider-rates        | RP      -       -     R          -          RP
      prescriptions      | -       -       -     -          A          A
      payouts            | RA      -       -     R          -          RA
      catalog            | -       R       RA    R          R          RA
      support            | -       RA      -     R          -          RA
      leads              | -       A       A     -          -          A
      coupons            | R       R       RA    -          -          RA
      approvals          | P       P       P     P          -          PA
      staff              | -       -       -     R          -          RA
      audit              | -       -       -     R          -          R
      messages           | -       R       -     R          -          R
      team-chat          | U       U       U     U          U          U
      system             | -       -       -     -          -          R
      """;

  @Test
  void eachRoleHoldsWhatTheMatrixGives() {
    TreeMap<String, List<String>> expected = new TreeMap<>();
    List<String> lines = MATRIX.lines().toList();
    String[] roles = lines.get(0).split("\\|")[1].trim().split("\\s+");
    for (String role : roles) {
      expected.put(role, new java.util.ArrayList<>());
    }
    for (String line : lines.subList(1, lines.size())) {
      String[] cells = line.split("\\|")[1].trim().split("\\s+");
      for (int i = 0; i < roles.length; i++) {
        for (char kind : cells[i].replace("-", "").toCharArray()) {
          String word =
              kind == 'R' ? "read" : kind == 'P' ? "prepare" : kind == 'U' ? "use" : "act";
          expected.get(roles[i]).add(line.split("\\|")[0].trim() + ":" + word);
        }
      }
    }
    for (StaffRole role : StaffRole.values()) {
      assertThat(StaffRight.keys(holder(role)))
          .as(role.label())
          .containsExactlyInAnyOrderElementsOf(expected.get(role.key()));
    }
  }

  @Test
  void onlyAnEnabledMemberOfStaffWithARoleHoldsARight() {
    assertThat(StaffRight.ORDERS_READ.allows(null)).isFalse();
    assertThat(StaffRight.keys(person(AccountKind.ADMIN, true))).isEmpty();
    assertThat(StaffRight.keys(person(AccountKind.PLATFORM_STAFF, true, "support"))).isEmpty();
    assertThat(StaffRight.keys(person(AccountKind.PLATFORM_STAFF, false))).isEmpty();
    // A stored role name must never turn a member of staff into an admin.
    assertThat(StaffRight.keys(person(AccountKind.PLATFORM_STAFF, false, "admin"))).isEmpty();
    for (AccountKind kind :
        List.of(
            AccountKind.PHARMACY_OWNER,
            AccountKind.PHARMACY_STAFF,
            AccountKind.CUSTOMER,
            AccountKind.RIDER)) {
      assertThat(StaffRight.keys(person(kind, false, "support"))).as(kind.name()).isEmpty();
    }
  }

  @Test
  void aPersonWithTwoRolesHoldsTheRightsOfBoth() {
    Principal both = person(AccountKind.PLATFORM_STAFF, false, "finance", "support");

    assertThat(StaffRight.PAYOUTS_ACT.allows(both)).isTrue();
    assertThat(StaffRight.SUPPORT_ACT.allows(both)).isTrue();
    assertThat(StaffRight.STAFF_READ.allows(both)).isFalse();
  }

  @Test
  void theKeyIsTheNameThatTheAdminAppUses() {
    assertThat(Arrays.stream(StaffRight.values()).map(StaffRight::key))
        .containsExactlyElementsOf(
            Arrays.stream(StaffRight.values())
                .map(
                    right -> {
                      String name = right.name().toLowerCase(Locale.ROOT).replace('_', '-');
                      int last = name.lastIndexOf('-');
                      return name.substring(0, last) + ":" + name.substring(last + 1);
                    })
                .toList());
    assertThat(StaffRight.values())
        .allSatisfy(right -> assertThat(right.area()).as(right.key()).isNotBlank());
  }

  private static Principal holder(StaffRole role) {
    return role == StaffRole.ADMIN
        ? person(AccountKind.ADMIN, false)
        : person(AccountKind.PLATFORM_STAFF, false, role.key());
  }

  private static Principal person(AccountKind kind, boolean disabled, String... roles) {
    return new Principal(
        UUID.randomUUID(), kind, null, disabled, false, null, List.of(), List.of(roles));
  }
}
