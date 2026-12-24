package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The money of a cash-out came back or never left (CSH-9). It is asked for when the cash-out was
 * marked as paid, was approved by a second person, or is above the limit of one person.
 */
@Component
class CashoutFailedApproval implements ApprovalAction {

  static final String TYPE = "cashout.correct";

  private final CashoutBook book;
  private final RiderCashoutRepository cashouts;
  private final AuditNames names;

  CashoutFailedApproval(CashoutBook book, RiderCashoutRepository cashouts, AuditNames names) {
    this.book = book;
    this.names = names;
    this.cashouts = cashouts;
  }

  record Values(UUID id, String code, String note, UUID by) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Return a cash-out to the rider's wallet";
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
    return Map.of("status", book.lock(id(values)).getStatus());
  }

  @Override
  public void run(Run run) {
    JsonNode values = run.values();
    run.audit()
        .accept(
            book.fail(
                book.lock(id(values)),
                UUID.fromString(values.path("by").asText()),
                values.path("code").asText(),
                values.path("note").textValue(),
                run.requestId()));
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    RiderCashout row = cashouts.findById(id(values)).orElseThrow();
    boolean paid = row.getDecidedAt() != null;
    List<Fact> facts = new ArrayList<>();
    facts.add(CashCorrectionApproval.rider(names, row.getAccountId()));
    facts.add(Fact.money("Amount", RiderRules.rupees(row.getAmount())));
    if (row.getSentAt() != null) {
      facts.add(Fact.time("Marked as sent", row.getSentAt()));
    }
    if (paid) {
      facts.add(Fact.time("Marked as paid", row.getDecidedAt()));
      facts.add(
          Fact.text(
              "Reference",
              row.getReference() == null ? "No reference was stored" : row.getReference()));
    }
    return new Sheet(
        facts,
        List.of(
            new Change(
                "Cash-out",
                "text",
                paid ? "Paid" : "Sent",
                (paid ? "Paid, then returned" : "Transfer failed") + ". The rider can ask again")),
        List.of(),
        List.of(
            new Warning(
                "The rider can ask for this money again after this. Look at the bank first."
                    + " Approve it only when no transfer was made, or when the bank confirms that"
                    + " the money did not arrive or came back.",
                null)));
  }

  private static UUID id(JsonNode values) {
    return UUID.fromString(values.path("id").asText());
  }
}
