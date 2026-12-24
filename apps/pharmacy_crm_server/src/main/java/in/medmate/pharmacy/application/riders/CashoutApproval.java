package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.application.riders.ports.RiderCash.Sums;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.domain.riders.RiderBankChange;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.approvals.CountedPayment;
import in.medmate.pharmacy.persistence.riders.RiderBankChangeRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.text.Masked;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

/** Releases one cash-out. Finance marks it as paid after the transfer. */
@Component
class CashoutApproval implements ApprovalAction {

  static final String TYPE = "cashout.pay";
  private static final Duration RECENT = Duration.ofDays(7);

  private final RiderCashoutRepository cashouts;
  private final CashoutTotals totals;
  private final RiderBankChangeRepository changes;
  private final RiderCash cash;
  private final AuditNames names;
  private final AppClock clock;

  CashoutApproval(
      RiderCashoutRepository cashouts,
      CashoutTotals totals,
      RiderBankChangeRepository changes,
      RiderCash cash,
      AuditNames names,
      AppClock clock) {
    this.cashouts = cashouts;
    this.totals = totals;
    this.changes = changes;
    this.cash = cash;
    this.names = names;
    this.clock = clock;
  }

  record Values(UUID id) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Pay a rider cash-out";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return true;
  }

  /** With the full number, so that an approval can never pay to another account. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    RiderCashout row = cashouts.lock(id(values)).orElseThrow();
    Map<String, Object> state = new LinkedHashMap<>();
    state.put("status", row.getStatus());
    state.put("amount", RiderRules.rupees(row.getAmount()));
    state.put("kind", row.getPayoutKind());
    state.put("holder", row.getAccountHolder());
    state.put("number", row.number());
    state.put("ifsc", row.getIfsc());
    return state;
  }

  @Override
  public void run(Run run) {
    RiderCashout row = cashouts.lock(id(run.values())).orElseThrow();
    row.approve(run.requestId(), run.at());
    run.audit()
        .accept(
            AuditEntry.of("cashout.approve", "cashout", row.getId())
                .change("approval", "waiting", "approved"));
  }

  @Override
  public List<CountedPayment> counted(UUID receiverId, Instant since) {
    return totals.counted(receiverId, since);
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    RiderCashout row = cashouts.findById(id(values)).orElseThrow();
    boolean bank = RiderBank.BANK.equals(row.getPayoutKind());
    Sums due = cash.sums(row.getAccountId());
    List<Fact> facts = new ArrayList<>();
    facts.add(Fact.time("Requested by the rider", row.getCreatedAt()));
    if (bank) {
      facts.add(Fact.text("Account holder", row.getAccountHolder()));
      facts.add(Fact.number("Account number", Masked.tail(row.number())));
      facts.add(Fact.text("IFSC", row.getIfsc()));
    } else {
      facts.add(Fact.number("UPI id", Masked.upi(row.number())));
    }
    facts.add(Fact.money("Cash that the rider still holds", due.held().toPlainString()));
    if (due.owed().signum() != 0) {
      facts.add(Fact.money("Missing cash that the rider owes", due.owed().toPlainString()));
    }
    List<Warning> warnings = new ArrayList<>();
    Set<UUID> same =
        totals.others(row.getAccountId(), clock.instant().minus(ApprovalRules.TOTAL_OVER));
    if (!same.isEmpty()) {
      warnings.add(
          new Warning(
              "The same account also belongs to a cash-out of "
                  + names.accounts(same).values().stream()
                      .map(name -> name == null ? "a rider without a name" : name)
                      .sorted()
                      .collect(Collectors.joining(", "))
                  + ". Both count as one receiver.",
              null));
    }
    for (RiderBankChange change :
        changes.findByAccountIdAndChangedAtAfterOrderByChangedAtDesc(
            row.getAccountId(), clock.instant().minus(RECENT))) {
      warnings.add(
          new Warning(
              "The rider changed the bank details. This cash-out goes to the details that it was"
                  + " requested with.",
              change.getChangedAt()));
    }
    warnings.addAll(
        Warning.unusual(
            BigDecimal.valueOf(row.getAmount()),
            cashouts.largest(row.getAccountId(), Limit.of(1)).stream().findFirst().orElse(null)));
    return new Sheet(facts, List.of(), List.of(), warnings);
  }

  private static UUID id(JsonNode values) {
    return UUID.fromString(values.path("id").asText());
  }
}
