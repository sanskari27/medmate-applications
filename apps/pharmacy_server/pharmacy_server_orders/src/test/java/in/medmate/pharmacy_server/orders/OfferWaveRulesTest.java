package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class OfferWaveRulesTest {

    private static final Instant CREATED = Instant.parse("2026-06-01T00:00:00Z");

    @Test
    void anEmptyNearWaveJumpsToTheWideWave() {
        OfferWaveRules.Decision decision = OfferWaveRules.afterNotify("NEAR", 0, CREATED, CREATED.plusSeconds(1), 45);
        assertThat(decision.close()).isFalse();
        assertThat(decision.nextAction()).isEqualTo("WIDE");
        assertThat(decision.nextAt()).isEqualTo(CREATED.plusSeconds(1));
        assertThat(decision.zeroTag()).isEqualTo("near");
    }

    @Test
    void anAllEmptyOfferWaitsUntilFortyFiveSecondsThenRetries() {
        OfferWaveRules.Decision early = OfferWaveRules.afterNotify("WIDE", 0, CREATED, CREATED.plusSeconds(2), 45);
        assertThat(early.close()).isFalse();
        assertThat(early.nextAction()).isEqualTo("WIDE_RETRY");
        assertThat(early.nextAt()).isEqualTo(CREATED.plusSeconds(45));

        OfferWaveRules.Decision again =
                OfferWaveRules.afterNotify("WIDE_RETRY", 0, CREATED, CREATED.plusSeconds(45), 45);
        assertThat(again.close()).isTrue();
        assertThat(again.zeroTag()).isEqualTo("wide_retry");
    }

    @Test
    void aWideWaveWithNobodyAfterANotifiedNearWaveCloses() {
        Instant later = CREATED.plusSeconds(50);
        OfferWaveRules.Decision decision = OfferWaveRules.afterNotify("WIDE", 0, CREATED, later, 45);
        assertThat(decision.close()).isTrue();
        assertThat(decision.zeroTag()).isEqualTo("wide");
    }

    @Test
    void aNotifiedWideWaveGetsAGraceWindow() {
        OfferWaveRules.Decision decision = OfferWaveRules.afterNotify("WIDE", 2, CREATED, CREATED.plusSeconds(50), 45);
        assertThat(decision.close()).isFalse();
        assertThat(decision.nextAction()).isEqualTo("GRACE");
        assertThat(decision.nextAt()).isEqualTo(CREATED.plusSeconds(95));
    }

    @Test
    void uniqueIndexViolationIsTheSameConflict() {
        DataIntegrityViolationException exception = new DataIntegrityViolationException(
                "could not execute",
                new IllegalStateException("duplicate key value violates customer_order_one_active_rider"));
        assertThat(ClaimFailure.uniqueActiveRider(exception)).isTrue();
        assertThat(ClaimFailure.uniqueActiveRider(new DataIntegrityViolationException("other")))
                .isFalse();
    }
}
