package in.medmate.pharmacy.domain.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PayoutRulesTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void commissionFollowsWhatTheCustomerKept() {
    PharmacyPayout row =
        PharmacyPayout.due(
            UUID.randomUUID(),
            UUID.randomUUID(),
            new BigDecimal("333.33"),
            new BigDecimal("10"),
            Instant.EPOCH);
    assertThat(row.getCommission()).isEqualByComparingTo("33.33");
    assertThat(row.getNet()).isEqualByComparingTo("300.00");
    row.giveBack(new BigDecimal("33.33"));
    assertThat(row.getNet()).isEqualByComparingTo("270.00");
    row.giveBack(new BigDecimal("999"));
    assertThat(row.getReturned()).isEqualByComparingTo("333.33");
    assertThat(row.getNet()).isEqualByComparingTo("0.00");
  }

  @Test
  void requestsAreChecked() throws Exception {
    new PayoutRules();
    assertThat(PayoutRules.status(null)).isEmpty();
    assertThat(PayoutRules.status(" due ")).isEqualTo("due");
    assertThat(PayoutRules.status("paid")).isEqualTo("paid");
    assertThatThrownBy(() -> PayoutRules.status("late")).hasMessage(PayoutRules.STATUS);
    LocalDate today = LocalDate.of(2026, 12, 23);
    assertThat(PayoutRules.day(null, today)).isEqualTo(today);
    assertThat(PayoutRules.day(" ", today)).isEqualTo(today);
    assertThat(PayoutRules.day("2026-12-01", today)).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThatThrownBy(() -> PayoutRules.day("1 Dec", today)).hasMessage(PayoutRules.DATE);
    assertThat(PayoutRules.number(null, 25, 100)).isEqualTo(25);
    assertThat(PayoutRules.number(" ", 25, 100)).isEqualTo(25);
    assertThat(PayoutRules.number("50", 25, 100)).isEqualTo(50);
    assertThatThrownBy(() -> PayoutRules.number("0", 25, 100)).hasMessage(PayoutRules.PAGE);
    assertThatThrownBy(() -> PayoutRules.number("101", 25, 100)).hasMessage(PayoutRules.PAGE);

    UUID id = UUID.randomUUID();
    var payment =
        PayoutRules.payment(
            JSON.readTree("{\"ids\":[\"" + id + "\",\"" + id + "\"],\"reference\":\" UTR \"}"));
    assertThat(payment.ids()).containsExactly(id);
    assertThat(payment.reference()).isEqualTo("UTR");
    assertThatThrownBy(() -> PayoutRules.payment(null)).hasMessage(PayoutRules.IDS);
    refused("{\"ids\":[\"x\"]}", PayoutRules.IDS);
    refused("{\"ids\":[\"" + id + "\"]}", PayoutRules.REFERENCE);
    refused(
        "{\"ids\":[\"" + id + "\"],\"reference\":\"" + "x".repeat(101) + "\"}",
        PayoutRules.REFERENCE);
    var many = JSON.createObjectNode();
    var ids = many.putArray("ids");
    for (int at = 0; at <= PayoutRules.MAX_IDS; at++) {
      ids.add(UUID.randomUUID().toString());
    }
    assertThatThrownBy(() -> PayoutRules.payment(many)).hasMessage(PayoutRules.IDS);
    assertThat(PayoutRules.csv(List.of(List.of("a", "=b")))).endsWith("reference\na,'=b\n");
  }

  private static void refused(String body, String message) {
    assertThatThrownBy(() -> PayoutRules.payment(JSON.readTree(body))).hasMessage(message);
  }
}
