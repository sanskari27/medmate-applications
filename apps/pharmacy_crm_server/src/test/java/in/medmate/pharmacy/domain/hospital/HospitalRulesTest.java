package in.medmate.pharmacy.domain.hospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HospitalRulesTest {

  @Test
  void outstandingStartsAtZeroAndFloorsACredit() {
    assertThat(HospitalRules.outstanding(money("0"), money("0"), money("0")))
        .isEqualByComparingTo("0.00");
    assertThat(HospitalRules.outstanding(money("40.00"), money("10.00"), money("5.00")))
        .isEqualByComparingTo("25.00");
    assertThat(HospitalRules.outstanding(money("5.00"), money("10.00"), money("0.00")))
        .isEqualByComparingTo("0.00");
    assertThat(HospitalRules.advance(money("0"), money("0"), money("0")))
        .isEqualByComparingTo("0.00");
    assertThat(HospitalRules.advance(money("40.00"), money("10.00"), money("5.00")))
        .isEqualByComparingTo("0.00");
    assertThat(HospitalRules.advance(money("40.00"), money("0.00"), money("50.00")))
        .isEqualByComparingTo("10.00");
    assertThat(HospitalRules.advance(money("5.00"), money("10.00"), money("0.00")))
        .isEqualByComparingTo("5.00");
  }

  @Test
  void draftAndRepaymentRejectBadInput() {
    HospitalRules.Draft draft =
        HospitalRules.draft(
            Map.of("name", " City ", "phone", "9999999999", "contactName", " Ada "));
    assertThat(draft.name()).isEqualTo("City");
    assertThat(draft.contactName()).isEqualTo("Ada");
    assertThatThrownBy(
            () -> HospitalRules.draft(Map.of("name", "City", "phone", "12", "contactName", "Ada")))
        .isInstanceOf(HospitalRules.Invalid.class)
        .hasMessage(HospitalRules.PHONE);
    HospitalRules.Repayment repayment =
        HospitalRules.repayment(Map.of("amount", "10.50", "mode", "upi", "note", " ref "));
    assertThat(repayment.amount()).isEqualByComparingTo("10.50");
    assertThat(repayment.note()).isEqualTo("ref");
    assertThatThrownBy(() -> HospitalRules.repayment(Map.of("amount", "10.555", "mode", "cash")))
        .isInstanceOf(HospitalRules.Invalid.class)
        .hasMessage(HospitalRules.REPAYMENT);
    assertThat(HospitalRules.repaymentCode(1)).isEqualTo("HR-001");
    assertThat(HospitalRules.repaymentCode(1000)).isEqualTo("HR-1000");
  }

  @Test
  void rejectedDraftsAndRepayments() {
    new HospitalRules();
    invalid(() -> HospitalRules.draft(null));
    invalid(
        () -> HospitalRules.draft(Map.of("name", 1, "phone", "9999999999", "contactName", "Ada")));
    invalid(
        () ->
            HospitalRules.draft(Map.of("name", " ", "phone", "9999999999", "contactName", "Ada")));
    invalid(() -> HospitalRules.draft(Map.of("name", "City", "phone", 1, "contactName", "Ada")));
    invalid(() -> HospitalRules.draft(Map.of("name", "City", "phone", "12", "contactName", "Ada")));
    invalid(
        () -> HospitalRules.draft(Map.of("name", "City", "phone", "9999999999", "contactName", 1)));
    invalid(
        () ->
            HospitalRules.draft(Map.of("name", "City", "phone", "9999999999", "contactName", " ")));
    invalid(() -> HospitalRules.repayment(null));
    invalid(() -> HospitalRules.repayment(Map.of("amount", 1, "mode", "cash")));
    invalid(() -> HospitalRules.repayment(Map.of("amount", " ", "mode", "cash")));
    invalid(() -> HospitalRules.repayment(Map.of("amount", "nope", "mode", "cash")));
    invalid(() -> HospitalRules.repayment(Map.of("amount", "0", "mode", "cash")));
    invalid(() -> HospitalRules.repayment(Map.of("amount", "-1.00", "mode", "cash")));
    invalid(() -> HospitalRules.repayment(Map.of("amount", "1.00", "mode", "cheque")));
    invalid(() -> HospitalRules.repayment(Map.of("amount", "1.00", "mode", 1)));
    assertThat(HospitalRules.repayment(Map.of("amount", "1.00", "mode", "cash", "note", 1)).note())
        .isNull();
    assertThat(
            HospitalRules.repayment(Map.of("amount", "1.00", "mode", "card", "note", " ")).note())
        .isNull();
    invalid(() -> HospitalRules.idempotency(null));
    invalid(() -> HospitalRules.idempotency(" "));
    invalid(() -> HospitalRules.idempotency("k".repeat(65)));
    assertThat(HospitalRules.idempotency(" key ")).isEqualTo("key");
    assertThat(
            HospitalRules.draft(
                    Map.of("name", "City", "phone", " 9999999999 ", "contactName", "Ada"))
                .phone())
        .isEqualTo("9999999999");
  }

  @Test
  void persistedRowsKeepTheLedgerFields() {
    new Hospital();
    new HospitalRepayment();
    new HospitalRepaymentCounter();
    HospitalRules.Draft draft =
        HospitalRules.draft(
            Map.of("name", "City Hospital", "phone", "9999999999", "contactName", "Ada"));
    Hospital hospital =
        Hospital.open(UUID.randomUUID(), draft, Instant.parse("2026-12-13T04:30:00Z"));
    hospital.rename(draft);
    hospital.addGiven(new BigDecimal("2.00"));
    hospital.addReturned(new BigDecimal("1.00"));
    hospital.addRepaid(new BigDecimal("1.00"));
    assertThat(hospital.getName()).isEqualTo("City Hospital");
    assertThat(hospital.getPhone()).isEqualTo("9999999999");
    assertThat(hospital.getContactName()).isEqualTo("Ada");
    assertThat(hospital.getCreatedAt()).isEqualTo(Instant.parse("2026-12-13T04:30:00Z"));
    assertThat(hospital.outstanding()).isEqualByComparingTo("0.00");
    assertThat(hospital.advance()).isEqualByComparingTo("0.00");
    hospital.addRepaid(new BigDecimal("4.00"));
    assertThat(hospital.outstanding()).isEqualByComparingTo("0.00");
    assertThat(hospital.advance()).isEqualByComparingTo("4.00");
    HospitalRepayment repayment =
        HospitalRepayment.create(
            UUID.randomUUID(),
            hospital.getId(),
            "HR-001",
            HospitalRules.repayment(Map.of("amount", "1.00", "mode", "upi", "note", "settled")),
            "key",
            UUID.randomUUID(),
            hospital.getCreatedAt());
    assertThat(repayment.getHospitalId()).isEqualTo(hospital.getId());
    assertThat(repayment.getCode()).isEqualTo("HR-001");
    assertThat(repayment.getAmount()).isEqualByComparingTo("1.00");
    assertThat(repayment.getMode()).isEqualTo("upi");
    assertThat(repayment.getNote()).isEqualTo("settled");
    assertThat(repayment.getIdempotencyKey()).isEqualTo("key");
    assertThat(repayment.getRecordedAt()).isEqualTo(hospital.getCreatedAt());
    assertThat(HospitalRepaymentCounter.open(UUID.randomUUID()).issue()).isEqualTo(1);
  }

  private static void invalid(Runnable call) {
    assertThatThrownBy(call::run).isInstanceOf(HospitalRules.Invalid.class);
  }

  private static BigDecimal money(String value) {
    return new BigDecimal(value);
  }

  @Test
  void csvQuotesHospitalRows() {
    assertThat(HospitalRules.csv(List.of()))
        .isEqualTo("name,phone,contactName,outstanding,advance\n");
    assertThat(
            HospitalRules.csv(
                List.of(
                    new HospitalRules.HospitalCsvRow(
                        "City \"Care\"", "9886012345", "Ada", "10.00", "0.00"),
                    new HospitalRules.HospitalCsvRow(null, null, null, null, null))))
        .contains("\"City \"\"Care\"\"\"");
  }
}
