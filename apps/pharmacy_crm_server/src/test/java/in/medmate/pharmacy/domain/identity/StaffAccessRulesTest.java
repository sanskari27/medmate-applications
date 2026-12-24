package in.medmate.pharmacy.domain.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** docs/admin-portal/01-access-and-roles.md: the rules without a database. */
class StaffAccessRulesTest {

  private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

  @Test
  void onePlaceDecidesIfAPersonMayAct() { // 01 AC-10
    Account admin =
        Account.invite(
            UUID.randomUUID(), "+919800000001", "admin", "Asha", "a@x.example", null, NOW);
    assertThat(admin.state(NOW)).isEqualTo("invited");
    assertThat(admin.mayAct(NOW)).isTrue();
    admin.signedIn(NOW);
    assertThat(admin.state(NOW)).isEqualTo("active");
    Instant until = NOW.plus(AdminSuspension.LASTS);
    admin.suspend(until);
    assertThat(admin.mayAct(until.minusSeconds(1))).isFalse();
    assertThat(admin.state(until.minusSeconds(1))).isEqualTo("suspended");
    // Access returns at that moment, without any job.
    assertThat(admin.mayAct(until)).isTrue();
    assertThat(admin.state(until)).isEqualTo("active");
    admin.setDisabled(true);
    assertThat(admin.mayAct(until)).isFalse();
    assertThat(admin.state(NOW)).isEqualTo("disabled");
    admin.enable();
    // "Enable" also ends a suspension that is still running.
    assertThat(admin.mayAct(NOW)).isTrue();
    assertThat(admin.getProposedEmail()).isEqualTo("a@x.example");
    admin.setEmail("a@x.example");
    assertThat(admin.getProposedEmail()).isNull();
  }

  @Test
  void aSuspensionLastsADayAndCannotBeRepeatedForAWeek() {
    assertThat(AdminSuspension.LASTS).isEqualTo(Duration.ofHours(24));
    assertThat(AdminSuspension.AGAIN_AFTER).isEqualTo(Duration.ofDays(7));
  }

  @Test
  void aRecoveryCodeIsReadAsPeopleTypeIt() { // 01 ACC-13
    String shown = RecoveryRules.shown(3, "K7QF9XWM2P");
    assertThat(shown).isEqualTo("3-K7QF9-XWM2P");
    RecoveryRules.Typed typed = new RecoveryRules.Typed(3, "K7QF9XWM2P");
    assertThat(RecoveryRules.read(shown)).isEqualTo(typed);
    assertThat(RecoveryRules.read(" 3 k7qf9 xwm2p ")).isEqualTo(typed);
    for (String wrong : new String[] {null, "", "123456", "K7QF9-XWM2P", shown + "X"}) {
      assertThat(RecoveryRules.read(wrong)).as(wrong).isNull();
    }
    assertThat(new RecoveryRules()).isNotNull();
  }

  /** Fix round 3: one person cannot disable an admin, and with one admin nobody waits a week. */
  @Test
  void theEmailAboutAccessNamesAStepThatWorks() {
    String staff = StaffMails.access("Nia", "Asha", "added", List.of("finance"), false).body();
    assertThat(staff)
        .contains("press \"Disable\".")
        .contains("Asha can approve them after 24 hours");
    String admin = StaffMails.access("Nia", "Asha", "x", List.of("pharmacist"), true).body();
    assertThat(admin).contains("\"Change roles\" to take the role away.").doesNotContain("Disable");
  }

  @Test
  void aDeviceIsNamedInWordsOnly() {
    String chrome = "Mozilla/5.0 (Windows NT 10.0; Win64) Chrome/143.0 Safari/537.36";
    assertThat(DeviceNames.of(chrome)).isEqualTo("Chrome on Windows");
    assertThat(DeviceNames.of(chrome + " Edg/143.0")).isEqualTo("Edge on Windows");
    assertThat(DeviceNames.of("Mozilla/5.0 (iPhone; CPU like Mac OS X) CriOS/143 Safari/604"))
        .isEqualTo("Chrome on iPhone");
    assertThat(DeviceNames.of("Mozilla/5.0 (Linux; Android 15) Firefox/140"))
        .isEqualTo("Firefox on Android");
    assertThat(DeviceNames.of("okhttp/4.12")).isEqualTo("App on Android");
    assertThat(DeviceNames.of("MedMate/3 CFNetwork/1490 Darwin/25")).isEqualTo("App on iPhone");
    assertThat(DeviceNames.of("Mozilla/5.0 (Windows NT 10.0)")).isEqualTo("Windows");
    assertThat(DeviceNames.of("Firefox/140")).isEqualTo("Firefox");
    assertThat(DeviceNames.of("curl/8.7")).isNull();
    assertThat(DeviceNames.of(null)).isNull();
    assertThat(new DeviceNames()).isNotNull();
  }

  @Test
  void aRegistrationWarnsAMonthBeforeItEnds() { // 01 ACC-12
    PharmacistRegistration row = new PharmacistRegistration(UUID.randomUUID());
    LocalDate end = LocalDate.of(2027, 3, 31);
    row.record("KA-1", "Karnataka", end, UUID.randomUUID(), NOW);
    assertThat(row.state(end.minusDays(31))).isEqualTo("valid");
    assertThat(row.state(end.minusDays(30))).isEqualTo("ends_soon");
    assertThat(row.state(end)).isEqualTo("ends_soon");
    assertThat(row.valid(end)).isTrue();
    assertThat(row.state(end.plusDays(1))).isEqualTo("ended");
    assertThat(row.valid(end.plusDays(1))).isFalse();
  }

  /** The address is not confirmed, so the text must be of no use to a stranger. */
  @Test
  void theEmailsHoldNoCodeNoLinkAndNoFullNumber() { // 01 ACC-2
    StaffMails.Text staff = StaffMails.welcome(false, "+919812345678");
    assertThat(staff.body()).contains("5678").doesNotContain("98123").doesNotContain("http");
    assertThat(StaffMails.welcome(true, "+919812345678").body()).contains("as an admin");
    assertThat(StaffMails.recoveryUsed("Asha", null, 4).body())
        .contains("Device: Unknown")
        .contains("Codes left: 4");
    assertThat(StaffMails.recoveryUsed(null, "Chrome on Mac", 4).body())
        .contains("An admin without a name signed in")
        .contains("Chrome on Mac");
    assertThat(StaffMails.suspended("Asha", "Ravi", "Misuse", NOW, ZoneOffset.UTC).body())
        .contains("Ravi suspended Asha.")
        .contains("Ravi can also end the suspension earlier.")
        .contains("24 December 2026, 10:00");
    assertThat(StaffMails.changed("Asha", "is an admin now", "How").subject()).isNotBlank();
    assertThat(StaffMails.recoveryCreated("Asha").body())
        .contains("If Asha did not do this")
        .contains("Suspend now");
    assertThat(StaffMails.lifted("Asha", "Ravi", "Wrong person").body())
        .contains("Ravi suspended Asha and has ended the suspension early.")
        .contains("Reason: Wrong person");
    assertThat(StaffMails.removed().body()).contains("all your sessions are signed out");
    assertThat(new StaffMails()).isNotNull();
  }
}
