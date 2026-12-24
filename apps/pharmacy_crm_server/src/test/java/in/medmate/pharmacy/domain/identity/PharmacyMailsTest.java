package in.medmate.pharmacy.domain.identity;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.domain.identity.PharmacyMails.Text;
import org.junit.jupiter.api.Test;

class PharmacyMailsTest {

  @Test
  void eachDecisionSaysWhatWasDecidedWhyAndWhatIsNext() { // 20 COM-1
    new PharmacyMails();
    Text rejected =
        PharmacyMails.decision(" Care ", false, "admin", "reject", " Licence is expired ");
    assertThat(rejected.type()).isEqualTo("application_rejected");
    assertThat(rejected.body())
        .isEqualTo(
            "Care was not approved.\nReason: Licence is expired\nYou can sign in and submit a new application.\n");
    assertThat(type(false, "compliance", "approve")).isEqualTo("application_moved_on");
    assertThat(type(false, "admin", "approve")).isEqualTo("application_approved");
    assertThat(type(true, "admin", "approve")).isEqualTo("changes_approved");
    Text change = PharmacyMails.decision(null, true, "compliance", "reject", "Wrong number");
    assertThat(change.type()).isEqualTo("changes_rejected");
    assertThat(change.body()).contains("of Your pharmacy", "offline", "Reason: Wrong number");
    assertThat(PharmacyMails.decision(" ", true, "compliance", "approve", null)).isNull();
  }

  private static String type(boolean change, String stage, String decision) {
    return PharmacyMails.decision("Care", change, stage, decision, null).type();
  }
}
