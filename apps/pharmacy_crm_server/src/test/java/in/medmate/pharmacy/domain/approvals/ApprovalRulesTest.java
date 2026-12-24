package in.medmate.pharmacy.domain.approvals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ApprovalRulesTest {

  @Test
  void constructs() {
    assertThat(new ApprovalRules()).isNotNull();
    assertThat(new ReasonCodes()).isNotNull();
  }

  @Test
  void onePersonPaysUpToTheLimit() { // 03 AC-1, AC-3
    assertThat(ApprovalRules.alone(rupees("0"), rupees("5000"))).isTrue();
    assertThat(ApprovalRules.alone(rupees("0"), rupees("5000.01"))).isFalse();
    assertThat(ApprovalRules.alone(rupees("4000"), rupees("1000"))).isTrue();
    assertThat(ApprovalRules.alone(rupees("4000"), rupees("1000.01"))).isFalse();
    // Nothing leaves, so nobody else has to look at it.
    assertThat(ApprovalRules.alone(rupees("9000"), rupees("0"))).isTrue();
    assertThat(ApprovalRules.ONE_PERSON).isEqualTo(new ApprovalRules.OnePerson("5000.00", 24));
    assertThat(ApprovalRules.tooMuch("This rider"))
        .isEqualTo(
            "This rider would get more than ₹5,000 within 24 hours, so a second person must"
                + " approve it.");
    assertThat(ApprovalRules.room(rupees("1200"))).isEqualTo("3800.00");
    assertThat(ApprovalRules.room(rupees("9000"))).isEqualTo("0.00");
  }

  @Test
  void whatTwoPeopleDecidedOnePersonCannotUndo() {
    assertThat(ApprovalRules.failing(false, false, rupees("5000"))).isNull();
    assertThat(ApprovalRules.failing(false, false, rupees("5000.01"))).isEqualTo("amount");
    assertThat(ApprovalRules.failing(false, true, rupees("1"))).isEqualTo("approved");
    assertThat(ApprovalRules.failing(true, false, rupees("1"))).isEqualTo("paid");
  }

  @Test
  void aPaymentIsUnusualAboveTwiceTheLargest() {
    assertThat(ApprovalRules.unusual(rupees("2000"), rupees("1000"))).isFalse();
    assertThat(ApprovalRules.unusual(rupees("2000.01"), rupees("1000"))).isTrue();
  }

  @Test
  void anAmountInASentenceIsGroupedTheIndianWay() {
    assertThat(ApprovalRules.rupees(rupees("58"))).isEqualTo("₹58.00");
    assertThat(ApprovalRules.rupees(rupees("1190.5"))).isEqualTo("₹1,190.50");
    assertThat(ApprovalRules.rupees(rupees("105000"))).isEqualTo("₹1,05,000.00");
    assertThat(ApprovalRules.rupees(rupees("12345678.90"))).isEqualTo("₹1,23,45,678.90");
  }

  /** The shared rule. The ledgers of Tasks 7 and 8 use it. */
  @Test
  void aCorrectionIsNeverMoreThanItsEntry() { // 03 AC-6
    assertThat(ApprovalRules.correctable(rupees("5000"), rupees("0"), rupees("4500"))).isTrue();
    assertThat(ApprovalRules.correctable(rupees("5000"), rupees("4500"), rupees("500"))).isTrue();
    assertThat(ApprovalRules.correctable(rupees("5000"), rupees("4500"), rupees("501"))).isFalse();
    assertThat(ApprovalRules.correctable(rupees("-5000"), rupees("0"), rupees("5000"))).isTrue();
    assertThat(ApprovalRules.correctable(rupees("5000"), rupees("0"), rupees("0"))).isFalse();
    assertThat(ApprovalRules.correctable(rupees("5000"), rupees("0"), rupees("-1"))).isFalse();
  }

  @Test
  void aReasonNeedsACodeOfItsList() {
    assertThat(ReasonCodes.check("rider_stop", " fraud ", " ")).isEqualTo(reason("fraud", null));
    assertThat(ReasonCodes.check("rider_stop", "other", " Ten letters ").note())
        .isEqualTo("Ten letters");
    assertThatThrownBy(() -> ReasonCodes.check("rider_stop", null, null))
        .hasMessage("Choose a reason from the list.");
    assertThatThrownBy(() -> ReasonCodes.check("rider_stop", "left", null))
        .hasMessage("Choose a reason from the list.");
    for (String note : new String[] {null, "", "123456789"}) {
      assertThatThrownBy(() -> ReasonCodes.check("rider_stop", "other", note))
          .hasMessage("Explain the reason with at least 10 characters.");
    }
    assertThatThrownBy(() -> ReasonCodes.check("rider_stop", "fraud", "x".repeat(501)))
        .hasMessage("The note is longer than 500 characters.");
  }

  @Test
  void everyCancelCodeHasASentenceForTheCustomer() { // 03 AC-9
    for (ReasonCodes.Codes area : ReasonCodes.all()) {
      if (area.area().equals(ReasonCodes.ORDER_CANCEL)) {
        area.codes()
            .forEach(
                code ->
                    assertThat(ReasonCodes.told(ReasonCodes.ORDER_CANCEL, code.code()))
                        .endsWith(".")
                        .isNotBlank());
      }
    }
    // The pharmacy and the rider read the same sentence.
    assertThat(ReasonCodes.told(ReasonCodes.ORDER_CANCEL, "customer_asked")).doesNotContain("you");
    // A suspicion is never named.
    assertThat(ReasonCodes.told(ReasonCodes.ORDER_CANCEL, "suspected_fraud"))
        .isEqualTo(ReasonCodes.told(ReasonCodes.ORDER_CANCEL, "other"));
  }

  @Test
  void aStoredCodeHasTheWordsOfItsList() {
    assertThat(ReasonCodes.label("staff", "role_changed")).isEqualTo("Has another role now");
    assertThat(ReasonCodes.label("order", "shop_silent")).isEqualTo("The pharmacy did not answer");
    assertThat(ReasonCodes.label("pharmacy", "safety")).isEqualTo("Safety of patients");
    assertThat(ReasonCodes.label("rider", "safety")).isEqualTo("Safety");
    assertThat(ReasonCodes.label("rider", null)).isNull();
    assertThat(ReasonCodes.label(null, "gone")).isEqualTo("gone");
  }

  private static ReasonCodes.Reason reason(String code, String note) {
    return new ReasonCodes.Reason(code, note);
  }

  private static BigDecimal rupees(String amount) {
    return new BigDecimal(amount);
  }
}
