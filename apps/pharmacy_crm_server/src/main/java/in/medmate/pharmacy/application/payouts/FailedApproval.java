package in.medmate.pharmacy.application.payouts;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PharmacyPayment;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPaymentRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Marks a payment as failed (PAY-5). Its entries are due again. It is asked for when the payment
 * was marked as paid, needed a second person before, or is above the limit of one person.
 */
@Component
class FailedApproval implements ApprovalAction {

  static final String TYPE = "payout.failed";

  private final PaymentLedger ledger;
  private final PharmacyPaymentRepository payments;
  private final PharmacyRepository pharmacies;

  FailedApproval(
      PaymentLedger ledger, PharmacyPaymentRepository payments, PharmacyRepository pharmacies) {
    this.ledger = ledger;
    this.payments = payments;
    this.pharmacies = pharmacies;
  }

  record Values(UUID paymentId, String code, String note, UUID by) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Mark a payment as failed";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  @Override
  public Map<String, Object> state(JsonNode values) {
    return Map.of("status", ledger.payment(id(values)).getStatus());
  }

  @Override
  public void run(Run run) {
    JsonNode values = run.values();
    run.audit()
        .accept(
            ledger.fail(
                ledger.payment(id(values)),
                UUID.fromString(values.path("by").asText()),
                values.path("code").asText(),
                values.path("note").textValue(),
                run.requestId()));
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    PharmacyPayment payment = payments.findById(id(values)).orElseThrow();
    List<Fact> facts = new ArrayList<>();
    facts.add(
        Fact.pharmacy(
            pharmacies.findById(payment.getPharmacyId()).orElseThrow().getName(),
            payment.getPharmacyId()));
    facts.add(Fact.money("Amount", OrderRules.text(payment.getTotal())));
    facts.add(Fact.time("Marked as sent", payment.getSentAt()));
    if (payment.getPaidAt() != null) {
      facts.add(Fact.time("Marked as paid", payment.getPaidAt()));
    }
    if (payment.getReference() != null) {
      facts.add(Fact.text("Reference", payment.getReference()));
    }
    return new Sheet(
        facts,
        List.of(
            new Change(
                "Payment",
                "text",
                payment.getPaidAt() == null ? "Sent" : "Paid",
                "Failed, and its orders are due again")),
        List.of(),
        List.of(
            new Warning(
                "The shop can be paid again for these orders after this. Look at the bank first."
                    + " Approve it only when no transfer was made, or when the bank confirms that"
                    + " the money did not arrive or came back.",
                null)));
  }

  private static UUID id(JsonNode values) {
    return UUID.fromString(values.path("paymentId").asText());
  }
}
