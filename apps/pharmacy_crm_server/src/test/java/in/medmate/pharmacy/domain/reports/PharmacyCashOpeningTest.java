package in.medmate.pharmacy.domain.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PharmacyCashOpeningTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  @Test
  void theDayIsTodayOrEarlier() throws Exception {
    assertThat(PharmacyCashOpening.day(null, TODAY)).isEqualTo(TODAY);
    assertThat(PharmacyCashOpening.day(json("{}"), TODAY)).isEqualTo(TODAY);
    assertThat(PharmacyCashOpening.day(json("{\"day\":\"2026-12-22\"}"), TODAY))
        .isEqualTo(TODAY.minusDays(1));
    for (String wrong : List.of("2026-12-24", "today")) {
      JsonNode body = json("{\"day\":\"" + wrong + "\"}");
      assertThatThrownBy(() -> PharmacyCashOpening.day(body, TODAY))
          .hasMessage(PharmacyCashOpening.DAY);
    }
  }

  @Test
  void theAmountIsRupeesAndPaise() throws Exception {
    assertThat(PharmacyCashOpening.amount(json("{\"amount\":\"1200.50\"}")))
        .isEqualByComparingTo("1200.50");
    assertThat(PharmacyCashOpening.amount(json("{\"amount\":0}"))).isEqualByComparingTo("0");
    assertThatThrownBy(() -> PharmacyCashOpening.amount(null))
        .hasMessage(PharmacyCashOpening.AMOUNT);
    for (String wrong : List.of("-1", "1.234", "100000000", "cash")) {
      JsonNode body = json("{\"amount\":\"" + wrong + "\"}");
      assertThatThrownBy(() -> PharmacyCashOpening.amount(body))
          .hasMessage(PharmacyCashOpening.AMOUNT);
    }
  }

  private static JsonNode json(String text) throws Exception {
    return new ObjectMapper().readTree(text);
  }
}
