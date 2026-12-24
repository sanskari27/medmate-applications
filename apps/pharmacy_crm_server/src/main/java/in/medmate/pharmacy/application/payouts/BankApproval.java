package in.medmate.pharmacy.application.payouts;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.audit.AuditNames;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.PharmacyBankChange;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyBankChangeRepository;
import in.medmate.pharmacy.shared.text.Masked;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Puts new bank details of a pharmacy into use. */
@Component
class BankApproval implements ApprovalAction {

  static final String TYPE = "pharmacy.bank";

  private final PaymentLedger ledger;
  private final PharmacyBankChangeRepository changes;
  private final PharmacyRepository pharmacies;
  private final PharmacyBankNews news;
  private final AuditNames names;

  BankApproval(
      PaymentLedger ledger,
      PharmacyBankChangeRepository changes,
      PharmacyRepository pharmacies,
      PharmacyBankNews news,
      AuditNames names) {
    this.ledger = ledger;
    this.changes = changes;
    this.pharmacies = pharmacies;
    this.news = news;
    this.names = names;
  }

  record Values(UUID changeId, UUID pharmacyId, String reason, UUID by) {}

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Confirm the bank details of a pharmacy";
  }

  @Override
  public StaffRight right() {
    return StaffRight.PAYOUTS_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  /** Whoever typed the number cannot be the one who checks it. */
  @Override
  public Optional<String> barred(String targetId, UUID personId) {
    return personId.equals(changes.changedBy(UUID.fromString(targetId)))
        ? Optional.of(
            "You recorded these bank details, so another admin must confirm them. If there is no"
                + " other admin, reject this request and ask for it yourself. Then it runs after "
                + ApprovalRules.ONLY_ADMIN_WAITS.toHours()
                + " hours.")
        : Optional.empty();
  }

  /** The numbers of one change never change, so its state is enough. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    ledger.lock(UUID.fromString(values.path("pharmacyId").asText()));
    return Map.of("state", change(values).getState());
  }

  @Override
  public void run(Run run) {
    PharmacyBankChange change = change(run.values());
    change.ask(run.requestId());
    change.close(
        PharmacyBankChange.CONFIRMED, UUID.fromString(run.values().path("by").asText()), run.at());
    run.audit()
        .accept(
            PharmacyBanks.entry("bank.confirm", change, PharmacyBankChange.WAITING)
                .reason(run.values().path("reason").asText()));
    news.tell(pharmacies.findById(change.getPharmacyId()).orElseThrow(), change);
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    PharmacyBankChange change = change(values);
    RiderBank old = change.old();
    List<Fact> facts = new ArrayList<>();
    facts.add(
        Fact.pharmacy(
            pharmacies.findById(change.getPharmacyId()).orElseThrow().getName(),
            change.getPharmacyId()));
    facts.addAll(PaymentApproval.account(change.fresh(), change.getId()));
    facts.add(Fact.time("Recorded", change.getChangedAt()));
    facts.add(
        Fact.text(
            "Recorded by",
            names.accounts(List.of(change.getChangedBy())).get(change.getChangedBy())));
    facts.add(Fact.text("Phone number to call", change.getPhone()));
    return new Sheet(
        facts,
        List.of(
            new Change(
                "Account", "text", old == null ? null : masked(old), masked(change.fresh()))),
        List.of(),
        List.of(
            new Warning(
                old == null
                    ? "These are the first bank details of this pharmacy. Look at the proof first."
                    : "All later payments go to the new account. Look at the proof first.",
                null)));
  }

  static String masked(RiderBank bank) {
    return RiderBank.BANK.equals(bank.kind())
        ? Masked.tail(bank.accountNumber())
        : Masked.upi(bank.upiId());
  }

  private PharmacyBankChange change(JsonNode values) {
    return changes.findById(UUID.fromString(values.path("changeId").asText())).orElseThrow();
  }
}
