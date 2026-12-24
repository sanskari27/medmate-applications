package in.medmate.pharmacy.application.identity;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.text.Masked;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * ACC-5 for an admin: a disabled admin is a second voice in reserve, so one alone cannot use it.
 */
@Component
class AdminEnable implements ApprovalAction {

  static final String TYPE = "admin.enable";

  record Values(UUID accountId) {}

  private final AccountRepository accounts;
  private final AccessEnds ends;
  private final AppClock clock;

  AdminEnable(AccountRepository accounts, AccessEnds ends, AppClock clock) {
    this.accounts = accounts;
    this.ends = ends;
    this.clock = clock;
  }

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Enable an admin";
  }

  @Override
  public StaffRight right() {
    return StaffRight.STAFF_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  @Override
  public Map<String, Object> state(JsonNode values) {
    return Map.of("disabled", ends.admins(clock.instant()).find(id(values)).isDisabled());
  }

  @Override
  public void run(Run run) {
    Account person = ends.admins(run.at()).find(id(run.values()));
    person.enable();
    // An account that was disabled before this release can still have live sessions.
    ends.sessions(person, run.at());
    run.audit()
        .accept(
            AuditEntry.of(TYPE, "staff", person.getId())
                .change("status", "disabled", person.state(run.at())));
    ends.tell(person, "is an admin again", "The request was approved in the portal.");
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    Account person = accounts.findById(id(values)).orElseThrow();
    return new Sheet(
        List.of(
            Fact.text("Admin", person.getDisplayName()),
            Fact.number("Mobile", Masked.tail(person.getPhone()))),
        List.of(new Change("Access", "text", "None", "Admin, with every right of the portal")),
        List.of(),
        List.of(
            new Warning(
                "Whoever holds this mobile number gets in. Compare the number with the person.",
                null)));
  }

  private static UUID id(JsonNode values) {
    return UUID.fromString(values.path("accountId").asText());
  }
}
