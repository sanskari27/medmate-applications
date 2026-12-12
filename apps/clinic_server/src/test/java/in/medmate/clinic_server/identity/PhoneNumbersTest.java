package in.medmate.clinic_server.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneNumbersTest {

    @Test
    void normalizesAnIndianMobileNumber() {
        assertThat(PhoneNumbers.normalize("9876543210")).isEqualTo("+919876543210");
        assertThat(PhoneNumbers.normalize("98765 43210")).isEqualTo("+919876543210");
        assertThat(PhoneNumbers.normalize("+919876543210")).isEqualTo("+919876543210");
        assertThat(PhoneNumbers.normalize("12345")).isNull();
        assertThat(PhoneNumbers.normalize(null)).isNull();
    }
}
