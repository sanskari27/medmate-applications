package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.application.riders.ports.RiderCash.Sums;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import in.medmate.pharmacy.domain.riders.RiderTexts;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Takes back a deposit, a repayment, a shortage or an earlier correction (CSH-2). */
@Component
class CashCorrectionApproval implements ApprovalAction {

  static final String TYPE = "cash.correct";

  private static final Map<String, String> KINDS =
      Map.of(
          RiderCashEntry.DEPOSITED, "Deposit",
          RiderCashEntry.REPAID, "Repayment",
          RiderCashEntry.SHORTAGE, "Shortage",
          RiderCashEntry.CORRECTION, "Correction");

  private final RiderCashBook book;
  private final AuditNames names;
  private final AppClock clock;

  CashCorrectionApproval(RiderCashBook book, AuditNames names, AppClock clock) {
    this.book = book;
    this.names = names;
    this.clock = clock;
  }

  /**
   * @param held what the rider held when somebody asked
   */
  record Values(
      UUID riderId,
      UUID entryId,
      String amount,
      String code,
      String note,
      UUID by,
      String held,
      String owed) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Correct the cash of a rider";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  /** New collections and deposits do not matter. Another correction of the same entry does. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    UUID rider = id(values, "riderId");
    book.lock(rider);
    return Map.of("left", RiderCashBook.money(book.left(book.entry(rider, id(values, "entryId")))));
  }

  @Override
  public void run(Run run) {
    JsonNode values = run.values();
    UUID rider = id(values, "riderId");
    RiderCashEntry wrong = book.entry(rider, id(values, "entryId"));
    BigDecimal amount = new BigDecimal(values.path("amount").asText());
    book.check(wrong, amount);
    RiderCashEntry entry =
        RiderCashEntry.correction(
            wrong,
            amount,
            values.path("code").asText(),
            values.path("note").textValue(),
            null,
            run.requestId(),
            id(values, "by"),
            // Taken after the lock, so that the entries are in the order of their sums.
            clock.instant());
    run.audit().accept(book.add(TYPE, entry, book.sums(rider)));
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    RiderCashEntry wrong = book.entry(id(values, "riderId"), id(values, "entryId"));
    BigDecimal amount = new BigDecimal(values.path("amount").asText());
    List<Fact> facts = new ArrayList<>();
    facts.add(rider(names, wrong.getAccountId()));
    facts.add(Fact.text("Entry to correct", KINDS.get(wrong.getKind())));
    facts.add(Fact.money("Amount of the entry", RiderCashBook.money(wrong.size())));
    facts.add(Fact.time("Recorded", wrong.getRecordedAt()));
    facts.add(Fact.text("Receipt", RiderTexts.receipt(wrong.getId())));
    if (wrong.getReference() != null) {
      facts.add(Fact.text("Reference", wrong.getReference()));
    }
    facts.add(Fact.money("Taken back", RiderCashBook.money(amount)));
    return new Sheet(
        facts,
        changes(values, wrong.heldBack(amount), wrong.owedBack(amount)),
        List.of(),
        List.of());
  }

  /** Both sums as they were when somebody asked, and with this step. */
  static List<Change> changes(JsonNode values, BigDecimal held, BigDecimal owed) {
    Sums then =
        new Sums(
            new BigDecimal(values.path("held").asText()),
            new BigDecimal(values.path("owed").asText()));
    List<Change> changes = new ArrayList<>();
    if (held.signum() != 0) {
      changes.add(change("Cash held", then.held(), held));
    }
    if (owed.signum() != 0) {
      changes.add(change("Owed by the rider", then.owed(), owed));
    }
    return changes;
  }

  private static Change change(String label, BigDecimal before, BigDecimal step) {
    return new Change(
        label, "money", RiderCashBook.money(before), RiderCashBook.money(before.add(step)));
  }

  static Fact rider(AuditNames names, UUID accountId) {
    return Fact.rider(names.accounts(List.of(accountId)).get(accountId), accountId);
  }

  static UUID id(JsonNode values, String field) {
    return UUID.fromString(values.path(field).asText());
  }
}
