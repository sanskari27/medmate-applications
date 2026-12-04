package in.medmate.pharmacy_server.riders;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RiderWorkRatesTest {

    @Test
    void blankAmountsAreAllowedAndOutOfRangeAmountsAreRefused() {
        assertThat(RiderWorkRates.problem(RiderWorkRates.empty())).isNull();
        assertThat(RiderWorkRates.problem(new RiderWorkRates.Amounts(0, 6, 100_000)))
                .isNull();
        assertThat(RiderWorkRates.problem(null)).isEqualTo("Rates are required");
        assertThat(RiderWorkRates.problem(new RiderWorkRates.Amounts(-1, null, null)))
                .isEqualTo("A rate must be a whole number of rupees from 0 to 100000");
        assertThat(RiderWorkRates.problem(new RiderWorkRates.Amounts(1, 100_001, null)))
                .isEqualTo("A rate must be a whole number of rupees from 0 to 100000");
        assertThat(RiderWorkRates.problem(new RiderWorkRates.Amounts(1, 2, -1)))
                .isEqualTo("A rate must be a whole number of rupees from 0 to 100000");
    }
}
