package in.medmate.pharmacy.domain.reports;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PharmacyCashOpeningTest {

  @Test
  void openingKeepsTheStoredAmount() {
    PharmacyCashOpening opening = new PharmacyCashOpening();
    ReflectionTestUtils.setField(opening, "amount", new BigDecimal("250.00"));
    assertThat(opening.getAmount()).isEqualByComparingTo("250.00");
  }
}
