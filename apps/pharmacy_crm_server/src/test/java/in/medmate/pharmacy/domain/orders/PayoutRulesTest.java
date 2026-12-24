package in.medmate.pharmacy.domain.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PayoutRulesTest {

  @Test
  void commissionFollowsWhatTheCustomerKept() {
    PharmacyPayout row = row("333.33", "10");
    assertThat(row.getCommission()).isEqualByComparingTo("33.33");
    assertThat(row.getNet()).isEqualByComparingTo("300.00");
    PayoutCorrection some =
        PayoutCorrection.goods(row, BigDecimal.ZERO, new BigDecimal("33.33"), Instant.EPOCH);
    assertThat(row.getNet().add(some.getAmount())).isEqualByComparingTo("270.00");
    PayoutCorrection rest =
        PayoutCorrection.goods(
            row, new BigDecimal("33.33"), new BigDecimal("300.00"), Instant.EPOCH);
    assertThat(row.getNet().add(some.getAmount()).add(rest.getAmount())).isEqualByComparingTo("0");
    assertThat(rest.getReturned()).isEqualByComparingTo("300.00");
    assertThat(rest.getKind()).isEqualTo(PayoutCorrection.RETURN);
  }

  /** Many small returns give the same paisa as one return of everything. */
  @Test
  void returnsNeverLoseAPaisa() {
    PharmacyPayout row = row("100.00", "3.33");
    BigDecimal before = BigDecimal.ZERO;
    BigDecimal left = row.getNet();
    while (before.compareTo(row.getGross()) < 0) {
      BigDecimal worth = new BigDecimal("0.07").min(row.getGross().subtract(before));
      left = left.add(PayoutCorrection.goods(row, before, worth, Instant.EPOCH).getAmount());
      before = before.add(worth);
      assertThat(left).isEqualByComparingTo(row.earned(row.getGross().subtract(before)));
    }
    assertThat(left).isEqualByComparingTo("0");
  }

  private static PharmacyPayout row(String gross, String percent) {
    return PharmacyPayout.due(
        UUID.randomUUID(),
        UUID.randomUUID(),
        new BigDecimal(gross),
        new BigDecimal(percent),
        Instant.EPOCH);
  }

  @Test
  void requestsAreChecked() {
    new PayoutRules();
    assertThat(PayoutRules.status(null)).isEmpty();
    assertThat(PayoutRules.status(" due ")).isEqualTo("due");
    assertThat(PayoutRules.status("paid")).isEqualTo("paid");
    assertThatThrownBy(() -> PayoutRules.status("late")).hasMessage(PayoutRules.STATUS);
    assertThat(PayoutRules.paymentStatus("sent")).isEqualTo("sent");
    assertThatThrownBy(() -> PayoutRules.paymentStatus("due")).hasMessage(PayoutRules.STATUS);
    LocalDate today = LocalDate.of(2026, 12, 23);
    assertThat(PayoutRules.day(null, today)).isEqualTo(today);
    assertThat(PayoutRules.day(" ", today)).isEqualTo(today);
    assertThat(PayoutRules.day("2026-12-01", today)).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(PayoutRules.day("2099-12-31", today)).isEqualTo(LocalDate.of(2099, 12, 31));
    for (String wrong :
        List.of("1 Dec", "2026-13-01", "1999-12-31", "2100-01-01", "+999999999-12-31")) {
      assertThatThrownBy(() -> PayoutRules.day(wrong, today))
          .as(wrong)
          .hasMessage(PayoutRules.DATE);
    }
    assertThat(PayoutRules.number(null, 25, 100)).isEqualTo(25);
    assertThat(PayoutRules.number(" ", 25, 100)).isEqualTo(25);
    assertThat(PayoutRules.number("50", 25, 100)).isEqualTo(50);
    assertThatThrownBy(() -> PayoutRules.number("0", 25, 100)).hasMessage(PayoutRules.PAGE);
    assertThatThrownBy(() -> PayoutRules.number("101", 25, 100)).hasMessage(PayoutRules.PAGE);
  }

  @Test
  void aPaymentIsChecked() {
    UUID id = UUID.randomUUID();
    assertThat(PayoutRules.shops(List.of(id, id))).containsExactly(id);
    List<UUID> many = Stream.generate(UUID::randomUUID).limit(PayoutRules.MAX_SHOPS + 1L).toList();
    for (List<UUID> wrong :
        Arrays.asList(null, List.<UUID>of(), Collections.singletonList((UUID) null), many)) {
      assertThatThrownBy(() -> PayoutRules.shops(wrong)).hasMessage(PayoutRules.SHOPS);
    }
    assertThat(PayoutRules.amount(" 1000 ")).isEqualTo("1000.00");
    assertThat(PayoutRules.amount("-0.5")).isEqualTo("-0.50");
    for (String wrong : Arrays.asList(null, "", "1,000", "1.001", "1e3", "1234567890")) {
      assertThatThrownBy(() -> PayoutRules.amount(wrong)).hasMessage(PayoutRules.AMOUNT);
    }
    assertThat(PayoutRules.reference(" Utr 12/3 ")).isEqualTo("Utr 12/3");
    assertThat(PayoutRules.key("Utr 12/3")).isEqualTo(PayoutRules.key("uTR12/3 "));
    // The last one starts with a letter that only looks like a U.
    for (String wrong : Arrays.asList(null, " ", "- /", "x".repeat(101), "\u0531TR 1")) {
      assertThatThrownBy(() -> PayoutRules.reference(wrong)).hasMessage(PayoutRules.REFERENCE);
    }
    assertThat(PayoutRules.reason(" Week 51 ")).isEqualTo("Week 51");
    for (String wrong : Arrays.asList(null, " ", "x".repeat(501))) {
      assertThatThrownBy(() -> PayoutRules.reason(wrong)).hasMessage(PayoutRules.REASON);
    }
  }
}
