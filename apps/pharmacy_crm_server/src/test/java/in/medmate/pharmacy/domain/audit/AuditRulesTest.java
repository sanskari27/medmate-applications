package in.medmate.pharmacy.domain.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class AuditRulesTest {

  @Test
  void aReadNamesAtMost92Days() {
    assertThat(new AuditRules()).isNotNull();
    AuditRules.Days days = AuditRules.days(" 2026-10-01 ", "2026-12-31");
    assertThat(days.from()).isEqualTo(LocalDate.of(2026, 10, 1));
    assertThat(days.to()).isEqualTo(LocalDate.of(2026, 12, 31));
    assertThat(AuditRules.days("2026-12-24", "2026-12-24").to())
        .isEqualTo(LocalDate.of(2026, 12, 24));
    assertThatThrownBy(() -> AuditRules.days("2026-10-01", "2027-01-01"))
        .hasMessage("Choose at most 92 days.");
    assertThatThrownBy(() -> AuditRules.days("2026-12-02", "2026-12-01"))
        .hasMessage("The last day is before the first day.");
    assertThatThrownBy(() -> AuditRules.days(null, "2026-12-01"))
        .hasMessage("Choose the first and the last day.");
    assertThatThrownBy(() -> AuditRules.days("2026-12-01", "2026-13-01"))
        .hasMessage("Choose the first and the last day.");
  }

  @Test
  void readsTheOtherFilters() {
    assertThat(AuditRules.filter(null)).isEmpty();
    assertThat(AuditRules.filter(" a ")).isEqualTo("a");
    assertThat(AuditRules.mark(null)).isEmpty();
    assertThat(AuditRules.mark("urgent")).isEqualTo("urgent");
    assertThatThrownBy(() -> AuditRules.mark("odd")).hasMessage("Mark is not recognised.");
    assertThat(AuditRules.like("50%_A\\")).isEqualTo("%50\\%\\_a\\\\%");
  }

  @Test
  void aFullNumberNeedsAReason() {
    assertThat(AuditRules.reason(" Bank asked ")).isEqualTo("Bank asked");
    assertThatThrownBy(() -> AuditRules.reason(" ")).hasMessage("A reason is required.");
    assertThatThrownBy(() -> AuditRules.reason("x".repeat(501)))
        .hasMessage("The reason is longer than 500 characters.");
  }
}
