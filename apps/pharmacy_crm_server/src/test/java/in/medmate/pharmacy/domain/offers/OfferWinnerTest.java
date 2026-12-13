package in.medmate.pharmacy.domain.offers;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.domain.offers.OfferWinner.Candidate;
import in.medmate.pharmacy.domain.offers.OfferWinner.Saving;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class OfferWinnerTest {

  private static final BigDecimal MRP = new BigDecimal("100.00");

  @Test
  void twoOffersFlatAboveMrpAndPercent100() {
    Saving tied =
        OfferWinner.choose(
            new BigDecimal("40.00"),
            "med-a",
            List.of(
                candidate("OFR-001", "flat", "75.00", "all", null),
                candidate("OFR-002", "pct", "100.00", "product", "med-a")));
    assertThat(tied.id()).isEqualTo("OFR-002");
    assertThat(tied.amount()).isEqualByComparingTo("40.00");
    assertThat(tied.unitPrice()).isEqualByComparingTo("0.00");
    assertThat(tied.unitPrice().signum()).isZero();

    Saving percent =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate("OFR-001", "flat", "15.00", "all", null),
                candidate("OFR-002", "pct", "20.00", "product", "med-a")));
    assertThat(percent.id()).isEqualTo("OFR-002");
    assertThat(percent.amount()).isEqualByComparingTo("20.00");
    assertThat(percent.unitPrice()).isEqualByComparingTo("80.00");

    Saving flat =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate("OFR-002", "flat", "30.00", "product", "med-a"),
                candidate("OFR-001", "pct", "10.00", "all", null)));
    assertThat(flat.id()).isEqualTo("OFR-002");
    assertThat(flat.amount()).isEqualByComparingTo("30.00");

    Saving capped =
        OfferWinner.choose(
            new BigDecimal("40.00"),
            "med-a",
            List.of(candidate("OFR-009", "pct", "150.00", "all", null)));
    assertThat(capped.amount()).isEqualByComparingTo("40.00");
    assertThat(capped.unitPrice()).isEqualByComparingTo("0.00");

    Saving rounded =
        OfferWinner.choose(
            new BigDecimal("10.00"),
            "med-a",
            List.of(candidate("OFR-004", "pct", "33.33", "all", null)));
    assertThat(rounded.amount()).isEqualByComparingTo("3.33");
    assertThat(rounded.unitPrice()).isEqualByComparingTo("6.67");
  }

  @Test
  void tiesPreferProductThenTheHigherIdAndSkipWhatDoesNotMatch() {
    Saving product =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate("OFR-002", "flat", "10.00", "product", "med-a"),
                candidate("OFR-001", "flat", "10.00", "all", null)));
    assertThat(product.id()).isEqualTo("OFR-002");

    Saving later =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate("OFR-001", "flat", "10.00", "all", null),
                candidate("OFR-003", "flat", "10.00", "all", null)));
    assertThat(later.id()).isEqualTo("OFR-003");

    Saving earlier =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate("DEAL", "flat", "10.00", "all", null),
                candidate("SALE", "flat", "10.00", "all", null)));
    assertThat(earlier.id()).isEqualTo("DEAL");

    Saving unlabeled =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate(null, "flat", "10.00", "all", null),
                candidate("OFR-", "flat", "10.00", "all", null)));
    assertThat(unlabeled.id()).isNull();

    Saving parsed =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate("OFR-x", "flat", "10.00", "all", null),
                candidate("OFR-2", "flat", "10.00", "all", null)));
    assertThat(parsed.id()).isEqualTo("OFR-2");

    Saving matching =
        OfferWinner.choose(
            MRP,
            "med-a",
            List.of(
                candidate("OFR-009", "flat", "90.00", "product", "other"),
                candidate("OFR-008", "flat", "90.00", "store", null),
                candidate("OFR-007", "flat", "90.00", "product", null),
                candidate("OFR-001", "flat", "5.00", "all", "ignored")));
    assertThat(matching.id()).isEqualTo("OFR-001");
    assertThat(matching.amount()).isEqualByComparingTo("5.00");

    assertThat(
            OfferWinner.choose(
                MRP, "med-a", List.of(candidate("OFR-009", "flat", "90.00", "product", "other"))))
        .isNull();
    assertThat(
            OfferWinner.choose(
                new BigDecimal("0.01"),
                "med-a",
                List.of(candidate("OFR-001", "pct", "1.00", "all", null))))
        .isNull();
    Saving afterZero =
        OfferWinner.choose(
            new BigDecimal("0.01"),
            "med-a",
            List.of(
                candidate("OFR-001", "pct", "1.00", "all", null),
                candidate("OFR-002", "flat", "1.00", "all", null)));
    assertThat(afterZero.id()).isEqualTo("OFR-002");
    assertThat(afterZero.amount()).isEqualByComparingTo("0.01");
    assertThat(afterZero.unitPrice()).isEqualByComparingTo("0.00");

    assertThat(
            OfferWinner.choose(
                null, "med-a", List.of(candidate("OFR-001", "flat", "1.00", "all", null))))
        .isNull();
    assertThat(
            OfferWinner.choose(
                new BigDecimal("-1.00"),
                "med-a",
                List.of(candidate("OFR-001", "flat", "1.00", "all", null))))
        .isNull();
    assertThat(OfferWinner.choose(MRP, "med-a", null)).isNull();
    assertThat(OfferWinner.choose(MRP, "med-a", List.of())).isNull();
    assertThat(
            OfferWinner.choose(
                BigDecimal.ZERO,
                "med-a",
                List.of(candidate("OFR-001", "flat", "5.00", "all", null))))
        .isNull();
    assertThat(
            OfferWinner.choose(
                    MRP, null, List.of(candidate("OFR-001", "flat", "5.00", "all", null)))
                .id())
        .isEqualTo("OFR-001");
  }

  @Test
  void winnerCanBeConstructed() throws Exception {
    Constructor<?> constructor = OfferWinner.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private static Candidate candidate(
      String id, String type, String value, String scope, String target) {
    return new Candidate(id, type, new BigDecimal(value), scope, target);
  }
}
