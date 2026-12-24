package in.medmate.pharmacy.application.identity;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.identity.AccessEnds.Admins;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.text.Masked;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** ACC-7: an admin loses the access for good, after a second person agreed. */
@Component
class AdminRemoval implements ApprovalAction {

  static final String TYPE = "admin.disable";

  record Values(UUID accountId, UUID askedBy, String reasonCode, String note) {}

  private final AccountRepository accounts;
  private final AccessEnds ends;
  private final OpenWork work;
  private final AppClock clock;

  AdminRemoval(AccountRepository accounts, AccessEnds ends, OpenWork work, AppClock clock) {
    this.accounts = accounts;
    this.ends = ends;
    this.work = work;
    this.clock = clock;
  }

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Remove an admin";
  }

  @Override
  public StaffRight right() {
    return StaffRight.STAFF_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  /** A suspension in the meantime changes nothing about the decision, so it is not named here. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    return Map.of("disabled", ends.admins(clock.instant()).find(id(values)).isDisabled());
  }

  /** The person concerned may be the one who approves: then two people agreed about it. */
  @Override
  public void run(Run run) {
    Admins admins = ends.admins(run.at());
    Account person = admins.find(id(run.values()));
    List<Account> others = admins.activeWithout(person.getId());
    if (others.isEmpty()) {
      throw ApiException.conflict(AccessEnds.LAST);
    }
    UUID askedBy = UUID.fromString(run.values().path("askedBy").asText());
    UUID to =
        others.stream()
            .map(Account::getId)
            .filter(askedBy::equals)
            .findFirst()
            .orElse(others.get(0).getId());
    ends.disable(
        person,
        to,
        run.at(),
        new Reason(
            run.values().path("reasonCode").asText(), run.values().path("note").asText(null)),
        AuditEntry.of(TYPE, "staff", person.getId()),
        run.audit());
    ends.tellRemoved(person, "The request was approved in the portal.");
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    Account person = accounts.findById(id(values)).orElseThrow();
    OpenWork.Work open = work.of(person.getId());
    List<Fact> facts = new ArrayList<>();
    facts.add(Fact.text("Admin", person.getDisplayName()));
    facts.add(Fact.text("Mobile", Masked.tail(person.getPhone())));
    facts.add(Fact.text("Reason", ReasonCodes.label("staff", values.path("reasonCode").asText())));
    facts.add(Fact.text("Support cases that go back to the queue", "" + open.cases().size()));
    facts.add(Fact.text("Opening stock sheets that move", "" + open.sheets().size()));
    return new Sheet(
        facts,
        List.of(new Change("Access", "text", "Admin", "None. All sessions end at once")),
        List.of(),
        List.of());
  }

  private static UUID id(JsonNode values) {
    return UUID.fromString(values.path("accountId").asText());
  }
}
