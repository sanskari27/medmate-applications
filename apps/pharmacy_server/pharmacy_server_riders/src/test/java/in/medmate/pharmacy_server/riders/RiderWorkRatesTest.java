package in.medmate.pharmacy_server.riders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RiderWorkRatesTest {

    @Test
    void blankAmountsAreAllowedAndOutOfRangeAmountsAreRefused() {
        assertThat(RiderWorkRates.problem(RiderWorkRates.empty())).isNull();
        assertThat(RiderWorkRates.problem(
                        new RiderWorkRates.Amounts(0, 6, List.of(new RiderWorkRates.Stage(8, 100_000)))))
                .isNull();
        assertThat(RiderWorkRates.problem(null)).isEqualTo("Rates are required");
        assertThat(RiderWorkRates.problem(-1, null, List.of()))
                .isEqualTo("A rate must be a whole number of rupees from 0 to 100000");
        assertThat(RiderWorkRates.problem(1, 100_001, List.of()))
                .isEqualTo("A rate must be a whole number of rupees from 0 to 100000");
        assertThat(RiderWorkRates.problem(1, 2, null)).isEqualTo("Daily bonus stages are required");
        assertThat(RiderWorkRates.problem(1, 2, List.of(new RiderWorkRates.StageDraft(0, 10))))
                .isEqualTo("A stage needs a whole order count from 1 to 10000");
        assertThat(RiderWorkRates.problem(
                        1, 2, List.of(new RiderWorkRates.StageDraft(5, 40), new RiderWorkRates.StageDraft(5, 80))))
                .isEqualTo("Each daily bonus stage needs its own order count");
        assertThat(RiderWorkRates.problem(1, 2, List.of(new RiderWorkRates.StageDraft(5, -1))))
                .isEqualTo("A stage bonus must be a whole number of rupees from 0 to 100000");
    }

    @Test
    void aDayPaysEveryStageTheRiderHasReached() {
        List<RiderWorkRates.Stage> stages = RiderWorkRates.stages(
                List.of(new RiderWorkRates.StageDraft(10, 150), new RiderWorkRates.StageDraft(5, 50)));
        assertThat(stages).containsExactly(new RiderWorkRates.Stage(5, 50), new RiderWorkRates.Stage(10, 150));
        assertThat(RiderWorkRates.bonusRupees(stages, 0)).isZero();
        assertThat(RiderWorkRates.bonusRupees(stages, 4)).isZero();
        assertThat(RiderWorkRates.bonusRupees(stages, 5)).isEqualTo(50);
        assertThat(RiderWorkRates.bonusRupees(stages, 9)).isEqualTo(50);
        assertThat(RiderWorkRates.bonusRupees(stages, 10)).isEqualTo(200);
    }
}
