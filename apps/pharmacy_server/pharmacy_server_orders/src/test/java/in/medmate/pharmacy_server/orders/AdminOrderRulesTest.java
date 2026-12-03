package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class AdminOrderRulesTest {

    @Test
    void parseDefaultsAndNormalisesKnownFilters() {
        AdminOrderRules.Parsed parsed = AdminOrderRules.parse(
                "  Ada  ",
                "confirmation_pending",
                "paid",
                "upi",
                "instant",
                null,
                "2026-01-01T00:00:00Z",
                "2026-01-31T23:59:59Z",
                null);
        assertThat(parsed.problem()).isNull();
        assertThat(parsed.filter().pattern()).isEqualTo("%ada%");
        assertThat(parsed.filter().status()).isEqualTo("CONFIRMATION_PENDING");
        assertThat(parsed.filter().paymentStatus()).isEqualTo("PAID");
        assertThat(parsed.filter().paymentMethod()).isEqualTo("UPI");
        assertThat(parsed.filter().deliveryType()).isEqualTo("INSTANT");
        assertThat(parsed.filter().prescription()).isEqualTo("any");
        assertThat(parsed.filter().from()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(parsed.filter().to()).isEqualTo(Instant.parse("2026-01-31T23:59:59Z"));
        assertThat(parsed.filter().sort()).isEqualTo("newest");
    }

    @Test
    void parseRejectsUnknownAndInvertedRanges() {
        assertThat(AdminOrderRules.parse(null, "nope", null, null, null, null, null, null, null)
                        .problem())
                .isEqualTo("Status filter is not recognised");
        assertThat(AdminOrderRules.parse(null, null, "maybe", null, null, null, null, null, null)
                        .problem())
                .isEqualTo("Payment status filter is not recognised");
        assertThat(AdminOrderRules.parse(null, null, null, "cash", null, null, null, null, null)
                        .problem())
                .isEqualTo("Payment method filter is not recognised");
        assertThat(AdminOrderRules.parse(null, null, null, null, "slow", null, null, null, null)
                        .problem())
                .isEqualTo("Delivery type filter is not recognised");
        assertThat(AdminOrderRules.parse(null, null, null, null, null, "maybe", null, null, null)
                        .problem())
                .isEqualTo("Prescription filter is not recognised");
        assertThat(AdminOrderRules.parse(null, null, null, null, null, null, null, null, "price")
                        .problem())
                .isEqualTo("Sort is not recognised");
        assertThat(AdminOrderRules.parse(null, null, null, null, null, null, "not-a-date", null, null)
                        .problem())
                .isEqualTo("Date filter is not valid");
        assertThat(AdminOrderRules.parse(
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                "2026-02-01T00:00:00Z",
                                "2026-01-01T00:00:00Z",
                                null)
                        .problem())
                .isEqualTo("From must be before to");
    }

    @Test
    void parseAcceptsPrescriptionAndSortVariants() {
        AdminOrderRules.Parsed required =
                AdminOrderRules.parse(null, null, null, null, null, "required", null, null, "payable");
        assertThat(required.problem()).isNull();
        assertThat(required.filter().prescription()).isEqualTo("required");
        assertThat(required.filter().sort()).isEqualTo("payable");

        AdminOrderRules.Parsed none = AdminOrderRules.parse(null, null, null, null, null, "none", null, null, "oldest");
        assertThat(none.problem()).isNull();
        assertThat(none.filter().prescription()).isEqualTo("none");
        assertThat(none.filter().sort()).isEqualTo("oldest");
    }
}
