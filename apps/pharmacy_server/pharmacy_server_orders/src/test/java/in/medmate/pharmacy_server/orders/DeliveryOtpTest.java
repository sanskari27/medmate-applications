package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class DeliveryOtpTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void issuedCodesAreFourDigits() {
        for (int i = 0; i < 40; i++) {
            assertThat(DeliveryOtp.issue()).matches("\\d{4}");
        }
    }

    @Test
    void onlyAnExactCodeMatches() throws Exception {
        assertThat(DeliveryOtp.problem("12")).isEqualTo(DeliveryOtp.REQUIRED);
        assertThat(DeliveryOtp.problem("12345")).isEqualTo(DeliveryOtp.REQUIRED);
        assertThat(DeliveryOtp.problem("12a4")).isEqualTo(DeliveryOtp.REQUIRED);
        assertThat(DeliveryOtp.problem(null)).isEqualTo(DeliveryOtp.REQUIRED);
        assertThat(DeliveryOtp.problem("0042")).isNull();
        assertThat(DeliveryOtp.matches("0042", "0042")).isTrue();
        assertThat(DeliveryOtp.matches("0042", "0043")).isFalse();
        assertThat(DeliveryOtp.matches(null, "0042")).isFalse();
        assertThat(DeliveryOtp.supplied(json.readTree("{\"otp\":\" 1234 \"}"))).isEqualTo("1234");
        assertThat(DeliveryOtp.supplied(null)).isEmpty();
        assertThat(DeliveryOtp.supplied(json.readTree("{}"))).isEmpty();
    }
}
