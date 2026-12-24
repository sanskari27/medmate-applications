package in.medmate.pharmacy.application.riders;

import static in.medmate.pharmacy.application.riders.CashCorrectionApproval.changes;
import static in.medmate.pharmacy.application.riders.CashCorrectionApproval.id;
import static in.medmate.pharmacy.application.riders.CashCorrectionApproval.rider;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.application.riders.ports.RiderCash.Sums;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Moves missing cash from "held" to "owed by the rider" (CSH-5). */
@Component
class ShortageApproval implements ApprovalAction {

  static final String TYPE = "cash.shortage";

  private final RiderCashBook book;
  private final AuditNames names;
  private final AppClock clock;

  ShortageApproval(RiderCashBook book, AuditNames names, AppClock clock) {
    this.book = book;
    this.names = names;
    this.clock = clock;
  }

  record Values(UUID riderId, String amount, String reason, UUID by, String held, String owed) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Record missing cash of a rider";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  /** The rider may collect more in between. A deposit can be the missing cash, so it matters. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    UUID rider = id(values, "riderId");
    book.lock(rider);
    return Map.of("recorded", book.recorded(rider));
  }

  @Override
  public void run(Run run) {
    JsonNode values = run.values();
    UUID rider = id(values, "riderId");
    Sums now = book.sums(rider);
    BigDecimal amount =
        RiderCashBook.amount(values.path("amount").asText(), now.held(), RiderRules.DEPOSIT_HIGH);
    RiderCashEntry entry =
        RiderCashEntry.shortage(
            rider,
            amount,
            values.path("reason").asText(),
            run.requestId(),
            id(values, "by"),
            // Taken after the lock, so that the entries are in the order of their sums.
            clock.instant());
    run.audit().accept(book.add(TYPE, entry, now));
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    BigDecimal amount = new BigDecimal(values.path("amount").asText());
    return new Sheet(
        List.of(
            rider(names, id(values, "riderId")),
            Fact.money("Missing cash", RiderCashBook.money(amount))),
        changes(values, amount.negate(), amount),
        List.of(),
        List.of(
            new Warning(
                "The rider owes this amount from then on. It still counts for the limits of"
                    + " cash-outs and cash orders.",
                null)));
  }
}
