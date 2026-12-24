package in.medmate.pharmacy.domain.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RiderTextsTest {

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
  private static final Instant NOW = Instant.parse("2026-12-24T12:35:00Z");
  private static final UUID ID = UUID.fromString("1a2b3c4d-0000-4000-8000-000000000000");

  @Test
  void aReceiptHasAmountDateNumberAndWhatIsLeft() { // 13 AC-1
    assertThat(cash("deposited", "-3450", "0", "0", "0", "cash", null))
        .isEqualTo(
            "Cash received: MedMate received ₹3,450.00 in cash on 24 Dec 2026, 18:05."
                + " Receipt 1A2B3C4D. You now hold ₹0.00.");
    assertThat(cash("deposited", "-10", "0", "5", "0", "bank", "UTR 9"))
        .contains("₹10.00 by bank transfer, reference UTR 9, on 24 Dec 2026");
    // A deposit from before the release has no method.
    assertThat(cash("deposited", "-10", "0", "5", "0", null, null)).contains("₹10.00 on 24 Dec");
    assertThat(cash("repaid", "0", "-1000", "50", "2000", "upi", "U1"))
        .isEqualTo(
            "Repayment received: MedMate received ₹1,000.00 by UPI, reference U1, on 24 Dec 2026,"
                + " 18:05. Receipt 1A2B3C4D. You now hold ₹50.00 and owe ₹2,000.00.");
    assertThat(cash("collected", "299.5", "0", "299.5", "0", null, null))
        .isEqualTo(
            "Cash collected: You collected ₹299.50 on 24 Dec 2026, 18:05. You now hold ₹299.50.");
  }

  @Test
  void aShortageAndACorrectionSayWhatIsLeft() { // 13 AC-4
    assertThat(cash("shortage", "-3000", "3000", "0", "3000", null, null))
        .isEqualTo(
            "Missing cash: ₹3,000.00 of the cash that you collected is missing. MedMate recorded it"
                + " on 24 Dec 2026, 18:05. Number 1A2B3C4D. You now hold ₹0.00 and owe ₹3,000.00."
                + " Not right? Contact MedMate support.");
    assertThat(cash("correction", "4050", "0", "4050", "0", null, null))
        .isEqualTo(
            "Correction: MedMate corrected receipt 1A2B3C4D by ₹4,050.00 on 24 Dec 2026, 18:05. You"
                + " now hold ₹4,050.00.");
  }

  @Test
  void eachStateOfACashoutHasItsOwnWords() { // 13 AC-5
    RiderCashout row = asked(new RiderBank("bank", "Asha", "123456789012", "HDFC0001234", null));
    assertThat(text(row)).startsWith("Cash-out asked for: ").contains("₹1,200.00");
    row.send(ID, NOW);
    assertThat(text(row))
        .isEqualTo("Cash-out on its way: MedMate is making the transfer of ₹1,200.00.");
    row.pay(ID, "UTR 5", LocalDate.of(2026, 12, 23), NOW);
    assertThat(text(row))
        .isEqualTo(
            "Cash-out paid: ₹1,200.00 was sent to account •••• 9012 on 23 Dec 2026, reference"
                + " UTR 5.");
    row.fail(ID, "transfer_failed", "Our note", ID, NOW);
    assertThat(text(row))
        .isEqualTo(
            "Paid, then returned: The transfer of ₹1,200.00 on 23 Dec 2026, reference UTR 5 came"
                + " back. ₹1,200.00 is in your earnings again. Check your payout details, then ask"
                + " again.");

    row = asked(new RiderBank("upi", null, null, null, "asha@okaxis"));
    row.pay(ID, null, null, NOW);
    assertThat(text(row))
        .isEqualTo(
            "Cash-out paid: ₹1,200.00 was sent to UPI id as•••@okaxis on 24 Dec 2026. No reference"
                + " was stored.");

    row = asked(new RiderBank("upi", null, null, null, "asha@okaxis"));
    row.fail(ID, "typed_wrong", null, null, NOW);
    assertThat(text(row)).startsWith("Transfer failed: ").contains("in your earnings again");

    row = asked(new RiderBank("upi", null, null, null, "asha@okaxis"));
    row.reject(ID, "bank_wrong", "Our note", NOW);
    assertThat(text(row))
        .isEqualTo(
            "Cash-out not paid: Your cash-out of ₹1,200.00 was not paid. Your payout details are"
                + " not right. Change them in the app, then ask again. ₹1,200.00 is in your earnings"
                + " again.");
    // Rejected before this release.
    row = asked(new RiderBank("upi", null, null, null, "asha@okaxis"));
    row.reject(ID, null, null, NOW);
    assertThat(text(row)).contains("was not paid. ₹1,200.00 is in your earnings again.");
  }

  @Test
  void everyRejectionHasASentenceForTheRiderAndNoSuspicion() { // 13 AC-5
    ReasonCodes.all().stream()
        .filter(area -> area.area().equals(ReasonCodes.CASHOUT_REJECT))
        .flatMap(area -> area.codes().stream())
        .forEach(
            code ->
                assertThat(ReasonCodes.told(ReasonCodes.CASHOUT_REJECT, code.code()))
                    .endsWith(".")
                    .doesNotContainIgnoringCase("fraud"));
    assertThat(new RiderTexts()).isNotNull();
  }

  private static RiderCashout asked(RiderBank bank) {
    return RiderCashout.request(ID, 1200, bank, null, NOW);
  }

  private static String text(RiderCashout row) {
    RiderTexts.Text text = RiderTexts.cashout(row, INDIA);
    return text.title() + ": " + text.body();
  }

  private static String cash(
      String kind, String amount, String owed, String held, String debt, String how, String ref) {
    RiderCashLine line = mock(RiderCashLine.class);
    when(line.getId()).thenReturn(ID);
    when(line.getCorrectsId()).thenReturn(ID);
    when(line.getKind()).thenReturn(kind);
    when(line.getAmount()).thenReturn(new BigDecimal(amount));
    when(line.getOwed()).thenReturn(new BigDecimal(owed));
    when(line.getHeldAfter()).thenReturn(new BigDecimal(held));
    when(line.getOwedAfter()).thenReturn(new BigDecimal(debt));
    when(line.getRecordedAt()).thenReturn(NOW);
    when(line.getMethod()).thenReturn(how);
    when(line.getReference()).thenReturn(ref);
    RiderTexts.Text text = RiderTexts.cash(line, INDIA);
    return text.title() + ": " + text.body();
  }
}
