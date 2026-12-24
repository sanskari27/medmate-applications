package in.medmate.pharmacy.application.identity;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffMails;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.messages.MessageRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.text.Masked;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/** ACC-6: a new admin, after a second person agreed or the only admin waited 24 hours. */
@Component
class AdminCreation implements ApprovalAction {

  static final String TYPE = "admin.create";
  static final String TAKEN = "This phone number belongs to a MedMate account already.";

  /**
   * @param accountId chosen when it is asked for, so that the request and the account belong
   *     together in the history
   */
  record Values(UUID accountId, UUID askedBy, String displayName, String phone, String email) {}

  private final AccountRepository accounts;
  private final Outbox outbox;

  AdminCreation(AccountRepository accounts, Outbox outbox) {
    this.accounts = accounts;
    this.outbox = outbox;
  }

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Add an admin";
  }

  @Override
  public StaffRight right() {
    return StaffRight.STAFF_ACT;
  }

  @Override
  public boolean pays() {
    return false;
  }

  /** There is no row to lock yet. A second account with this number is refused by an index. */
  @Override
  public Map<String, Object> state(JsonNode values) {
    return Map.of("taken", taken(accounts, values.path("phone").asText()));
  }

  static boolean taken(AccountRepository accounts, String phone) {
    return accounts.existsByPhoneAndAccountType(phone, "admin")
        || accounts.existsByPhoneAndAccountType(phone, "staff");
  }

  @Override
  public void run(Run run) {
    JsonNode values = run.values();
    String phone = values.path("phone").asText();
    Account admin =
        Account.invite(
            UUID.fromString(values.path("accountId").asText()),
            phone,
            "admin",
            values.path("displayName").asText(),
            values.path("email").asText(),
            UUID.fromString(values.path("askedBy").asText()),
            run.at());
    try {
      accounts.saveAndFlush(admin);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict(TAKEN);
    }
    run.audit()
        .accept(
            AuditEntry.of(TYPE, "staff", admin.getId())
                .change("displayName", null, admin.getDisplayName())
                .change("phone", null, phone)
                .change("status", null, admin.state(run.at())));
    StaffMails.Text welcome = StaffMails.welcome(true, phone);
    outbox.email(
        new Outbox.Email(
            welcome.type(),
            admin.getProposedEmail(),
            phone,
            welcome.subject(),
            welcome.body(),
            "staff",
            admin.getId()));
    StaffMails.Text alert =
        StaffMails.changed(
            admin.getDisplayName(), "is an admin now", "The request was approved in the portal.");
    outbox.alertAdmins(alert.type(), alert.subject(), alert.body(), "staff", admin.getId());
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    return new Sheet(
        List.of(
            Fact.text("Name", values.path("displayName").asText()),
            Fact.number("Mobile", Masked.tail(values.path("phone").asText())),
            Fact.text("Email", MessageRules.masked(values.path("email").asText()))),
        List.of(new Change("Access", "text", "None", "Admin, with every right of the portal")),
        List.of(),
        List.of(
            new Warning(
                "Whoever holds this mobile number gets in. Compare the number with the person.",
                null)));
  }
}
