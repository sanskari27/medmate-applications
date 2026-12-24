package in.medmate.pharmacy.application.payouts;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PayoutCorrection;
import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PayoutCorrectionRepository;
import in.medmate.pharmacy.persistence.orders.PayoutEntryRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adds a correction to an order. The next payment of the shop contains it. */
@Component
class CorrectionApproval implements ApprovalAction {

  static final String TYPE = "payout.correct";

  private final PaymentLedger ledger;
  private final PharmacyPayoutRepository payouts;
  private final PayoutCorrectionRepository corrections;
  private final PayoutEntryRepository entries;
  private final CorrectionRules rules;
  private final PharmacyRepository pharmacies;

  CorrectionApproval(
      PaymentLedger ledger,
      PharmacyPayoutRepository payouts,
      PayoutCorrectionRepository corrections,
      PayoutEntryRepository entries,
      CorrectionRules rules,
      PharmacyRepository pharmacies) {
    this.ledger = ledger;
    this.payouts = payouts;
    this.corrections = corrections;
    this.entries = entries;
    this.rules = rules;
    this.pharmacies = pharmacies;
  }

  record Values(
      UUID pharmacyId,
      UUID payoutId,
      UUID correctsId,
      String amount,
      String code,
      String note,
      UUID by) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Correct a payout";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  /** A return or another correction in between makes the request fail. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    ledger.lock(id(values, "pharmacyId"));
    return Map.of("worth", OrderRules.text(entries.worth(id(values, "payoutId"))));
  }

  @Override
  public void run(Run run) {
    JsonNode values = run.values();
    PharmacyPayout payout = payouts.findById(id(values, "payoutId")).orElseThrow();
    UUID corrects = values.path("correctsId").isNull() ? null : id(values, "correctsId");
    BigDecimal amount = new BigDecimal(values.path("amount").asText());
    rules.check(payout, corrects, amount);
    String code = values.path("code").asText();
    String note = values.path("note").textValue();
    corrections.saveAndFlush(
        PayoutCorrection.manual(
            payout, corrects, amount, code, note, id(values, "by"), run.requestId(), run.at()));
    run.audit()
        .accept(
            AuditEntry.of(TYPE, "payout", payout.getId())
                .change("amount", null, amount)
                .reason(code, note));
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    PharmacyPayout payout = payouts.findById(id(values, "payoutId")).orElseThrow();
    BigDecimal worth = new BigDecimal(state.path("worth").asText());
    BigDecimal amount = new BigDecimal(values.path("amount").asText());
    return new Sheet(
        List.of(
            Fact.pharmacy(
                pharmacies.findById(payout.getPharmacyId()).orElseThrow().getName(),
                payout.getPharmacyId()),
            Fact.text("Correction", CorrectionRules.words(amount)),
            Fact.time("Delivered", payout.getDeliveredAt())),
        List.of(
            new Change(
                "Payout of the order",
                "money",
                OrderRules.text(worth),
                OrderRules.text(worth.add(amount)))),
        List.of(
            new Item(
                "order",
                payout.getOrderId().toString(),
                payout.getDeliveredAt(),
                OrderRules.text(payout.getNet()))),
        List.of());
  }

  private static UUID id(JsonNode values, String field) {
    return UUID.fromString(values.path(field).asText());
  }
}
