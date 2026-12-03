package in.medmate.pharmacy_server.cart.cashfree;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class CashfreeModesTest {

    @Test
    void cardIsOpenWhenAnyCardRailIsEligible() throws Exception {
        String json =
                """
                [
                  {"eligibility":true,"entity_value":"upi"},
                  {"eligibility":false,"entity_value":"credit_card"},
                  {"eligibility":true,"entity_value":"debit_card"}
                ]
                """;
        CashfreeModes modes = CashfreeModes.parse(new ObjectMapper().readTree(json));
        assertThat(modes.upi()).isTrue();
        assertThat(modes.card()).isTrue();
        assertThat(modes.enabled("UPI")).isTrue();
        assertThat(modes.enabled("CARD")).isTrue();
        assertThat(modes.enabled("COD")).isFalse();
    }

    @Test
    void aDisabledRailStaysClosed() throws Exception {
        String json =
                """
                [
                  {"eligibility":false,"entity_value":"upi"},
                  {"eligibility":false,"entity_value":"debit_card"}
                ]
                """;
        CashfreeModes modes = CashfreeModes.parse(new ObjectMapper().readTree(json));
        assertThat(modes).isEqualTo(CashfreeModes.NONE);
    }

    @Test
    void phoneKeepsTheLastTenIndianDigits() {
        assertThat(CashfreePayments.customerPhone("+91 98765 43210")).isEqualTo("9876543210");
        assertThat(CashfreePayments.customerPhone("09876543210")).isEqualTo("9876543210");
        assertThat(CashfreePayments.customerPhone("12345")).isNull();
    }

    @Test
    void returnUrlDefaultsToTheHttpsRedirect() {
        CashfreeOptions blank = new CashfreeOptions("TEST", "secret", null, null);
        assertThat(blank.returnUrlOrDefault()).isEqualTo(CashfreeOptions.DEFAULT_RETURN_URL);
        assertThat(blank.returnUrlOrDefault()).startsWith("https://");
        assertThat(blank.environment()).isEqualTo("sandbox");
    }

    @Test
    void gatewayOrderMarksPaidAndClosedStatuses() {
        assertThat(new CashfreePayments.GatewayOrder("o1", "PAID", null).paid()).isTrue();
        assertThat(new CashfreePayments.GatewayOrder("o1", "EXPIRED", null).closed())
                .isTrue();
        assertThat(new CashfreePayments.GatewayOrder("o1", "ACTIVE", null).paid())
                .isFalse();
        assertThat(new CashfreePayments.GatewayOrder("o1", "ACTIVE", null).closed())
                .isFalse();
    }
}
