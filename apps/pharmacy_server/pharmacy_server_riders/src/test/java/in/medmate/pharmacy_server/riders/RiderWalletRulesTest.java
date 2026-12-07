package in.medmate.pharmacy_server.riders;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RiderWalletRulesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void aMissingAmountTakesTheWholeBalance() throws Exception {
        assertThat(RiderWalletRules.cashout(null, 35).amount()).isEqualTo(35);
        assertThat(RiderWalletRules.cashout(json.readTree("{}"), 35).problem()).isNull();
        assertThat(RiderWalletRules.cashout(json.readTree("{\"amount\":10}"), 35)
                        .amount())
                .isEqualTo(10);
        assertThat(RiderWalletRules.cashout(json.readTree("{\"amount\":\"20\"}"), 35)
                        .amount())
                .isEqualTo(20);
    }

    @Test
    void anAmountMustFitTheBalance() throws Exception {
        assertThat(RiderWalletRules.cashout(JsonNodeFactory.instance.objectNode(), 0)
                        .problem())
                .isEqualTo(RiderWalletRules.EMPTY);
        assertThat(RiderWalletRules.cashout(json.readTree("{\"amount\":0}"), 35).problem())
                .isEqualTo(RiderWalletRules.AMOUNT_REQUIRED);
        assertThat(RiderWalletRules.cashout(json.readTree("{\"amount\":36}"), 35)
                        .problem())
                .isEqualTo(RiderWalletRules.OVER_BALANCE);
        assertThat(RiderWalletRules.cashout(json.readTree("{\"amount\":\"35.5\"}"), 40)
                        .problem())
                .isEqualTo(RiderWalletRules.AMOUNT_REQUIRED);
    }

    @Test
    void cashoutNeedsAConfirmedDestination() {
        assertThat(RiderWalletRules.payoutProblem(null)).isEqualTo(RiderWalletRules.PAYOUT_REQUIRED);
        assertThat(RiderWalletRules.payoutProblem(bank(false))).isEqualTo(RiderWalletRules.PAYOUT_REQUIRED);
        assertThat(RiderWalletRules.payoutProblem(bank(true))).isNull();
        assertThat(RiderWalletRules.payoutProblem(new RiderRules.Onboarding(
                        LocalDate.parse("1990-01-01"), null, null, true, "upi", null, null, null, "ria@okhdfc", true)))
                .isNull();
    }

    private static RiderRules.Onboarding bank(boolean accepted) {
        return new RiderRules.Onboarding(
                null, null, null, false, "bank", "Ria", "123456789012", "HDFC0001234", null, accepted);
    }
}
