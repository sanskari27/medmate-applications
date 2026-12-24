package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.AccessEnds.Admins;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.AuditFields;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AdminSuspension;
import in.medmate.pharmacy.domain.identity.StaffMails;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.AdminSuspensionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Who gets in and who does not: ACC-4 to ACC-8 and the urgent removal of an admin. */
@Service
public class StaffAccess {

  static final String ENDED = "This admin is not suspended any more. Reload the page.";
  private static final String URGENT = "urgent";
  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);

  /** So often one admin can end the sessions of the same colleague within {@link #ENDS_OVER}. */
  private static final int ENDS = 2;

  private static final Duration ENDS_OVER = Duration.ofHours(24);

  private final AccountRepository accounts;
  private final AdminSuspensionRepository suspensions;
  private final StaffAuditRepository staffLog;
  private final IdentityCommits commits;
  private final StaffPeople people;
  private final AccessEnds ends;
  private final Approvals approvals;
  private final Outbox outbox;
  private final StaffAudit audit;
  private final AppClock clock;

  public StaffAccess(
      AccountRepository accounts,
      AdminSuspensionRepository suspensions,
      StaffAuditRepository staffLog,
      IdentityCommits commits,
      StaffPeople people,
      AccessEnds ends,
      Approvals approvals,
      Outbox outbox,
      StaffAudit audit,
      AppClock clock) {
    this.accounts = accounts;
    this.suspensions = suspensions;
    this.staffLog = staffLog;
    this.commits = commits;
    this.people = people;
    this.ends = ends;
    this.approvals = approvals;
    this.outbox = outbox;
    this.audit = audit;
    this.clock = clock;
  }

  /**
   * ACC-4, for staff. An admin needs {@link #askRemoval} or {@link #suspend}, except one who never
   * signed in: that account has done nothing and counts nowhere, and its number can be wrong.
   */
  @Transactional
  public void disable(UUID id, String code, String note) {
    Principal actor = StaffPeople.admin();
    Reason reason = Reasons.require(ReasonCodes.STAFF_REMOVAL, code, note);
    Instant now = clock.instant();
    Account person = locked(id, actor, now);
    if (person.isDisabled()) {
      throw ApiException.conflict("This person is disabled already.");
    }
    boolean admin = admin(person);
    if (admin && !person.isInvited()) {
      throw ApiException.badRequest("Another admin must agree before an admin is disabled.");
    }
    ends.disable(
        person,
        actor.accountId(),
        now,
        reason,
        AuditEntry.of(admin ? AdminRemoval.TYPE : "staff.disable", "staff", id),
        audit::write);
    if (admin) {
      ends.tellRemoved(person, "Nobody had signed in to the account, so one admin withdrew it.");
    }
  }

  /**
   * ACC-5, for staff. An admin needs {@link #askEnable}. Sessions, access tokens and recovery codes
   * from before stay ended.
   */
  @Transactional
  public void enable(UUID id, String reasonRaw) {
    Principal actor = StaffPeople.admin();
    String reason = StaffPeople.reason(reasonRaw);
    Instant now = clock.instant();
    Account person = locked(id, actor, now);
    if (admin(person)) {
      throw ApiException.badRequest("Another admin must agree before an admin is enabled.");
    }
    notDisabled(person);
    person.enable();
    // An account that was disabled before this release can still have live sessions.
    ends.sessions(person, now);
    audit.write(
        AuditEntry.of("staff.enable", "staff", id)
            .change("status", "disabled", person.state(now))
            .reason(reason));
    people.tellAccess(person, "enabled");
  }

  /** ACC-5 for an admin: it makes an admin, so it needs a second person like ACC-6. */
  @Transactional
  public Receipt askEnable(UUID id, String reason) {
    Principal actor = StaffPeople.admin();
    Admins admins = ends.admins(clock.instant());
    admins.stillActs(actor.accountId());
    notDisabled(admins.find(id));
    return approvals.ask(
        new Ask(
            AdminEnable.TYPE,
            new Target("staff", id.toString()),
            null,
            new AdminEnable.Values(id),
            reason));
  }

  private static void notDisabled(Account person) {
    if (!person.isDisabled()) {
      throw ApiException.conflict("This person is not disabled.");
    }
  }

  /**
   * ACC-8. Everybody can be chosen, also the admin who asks. The recovery codes of somebody else
   * end too. The own ones stay: after a lost phone the next code is the way back in.
   */
  @Transactional
  public void endSessions(UUID id, String reasonRaw) {
    Principal actor = StaffPeople.admin();
    String reason = StaffPeople.reason(reasonRaw);
    Instant now = clock.instant();
    Account person = locked(id, actor, now);
    AuditEntry entry =
        AuditEntry.of("staff.sessions_end", "staff", id)
            .change("sessions", null, "ended")
            .reason(reason);
    if (admin(person) && !id.equals(actor.accountId())) {
      endOfAColleague(person, actor.accountId(), entry, reason, now);
    }
    ends.sessions(person, now);
    audit.write(entry);
  }

  /**
   * Again and again this would be a suspension without its limits, so it has its own limit and a
   * mail to everybody. A lost phone needs it once.
   */
  private void endOfAColleague(
      Account person, UUID by, AuditEntry entry, String reason, Instant now) {
    UUID id = person.getId();
    if (staffLog.sessionsEnded(id.toString(), by, now.minus(ENDS_OVER)) >= ENDS) {
      throw ApiException.conflict(
          "You ended the sessions of this admin twice within 24 hours. If somebody else uses the"
              + " account, press \"Suspend now\".");
    }
    int codes = ends.codes(id);
    entry.change("codesLeft", codes, 0);
    // The way back in is a code by SMS, so the limit of codes starts anew.
    commits.newCodes(person.getPhone());
    StaffMails.Text mail =
        StaffMails.sessionsEnded(
            person.getDisplayName(),
            accounts.findById(by).orElseThrow().getDisplayName(),
            reason,
            codes);
    outbox.alertAdmins(mail.type(), mail.subject(), mail.body(), "staff", id);
  }

  /** ACC-6. The account does not exist before the request is approved. */
  @Transactional
  public Receipt askAdmin(String phoneRaw, String nameRaw, String emailRaw, String reason) {
    Principal actor = StaffPeople.admin();
    UUID id = UUID.randomUUID();
    AdminCreation.Values values =
        new AdminCreation.Values(
            id,
            actor.accountId(),
            StaffPeople.name(nameRaw),
            StaffPeople.phone(phoneRaw),
            StaffPeople.email(emailRaw));
    if (AdminCreation.taken(accounts, values.phone())) {
      throw ApiException.conflict(AdminCreation.TAKEN);
    }
    return approvals.ask(
        new Ask(AdminCreation.TYPE, new Target("staff", id.toString()), null, values, reason));
  }

  /** ACC-7. The rules run again when the request is approved. */
  @Transactional
  public Receipt askRemoval(UUID id, String code, String note) {
    Principal actor = StaffPeople.admin();
    Reason reason = Reasons.require(ReasonCodes.STAFF_REMOVAL, code, note);
    Admins admins = ends.admins(clock.instant());
    admins.stillActs(actor.accountId());
    Account person = admins.find(id);
    if (person.isDisabled()) {
      throw ApiException.conflict("This person is disabled already.");
    }
    if (admins.activeWithout(id).isEmpty()) {
      throw ApiException.conflict(AccessEnds.LAST);
    }
    if (id.equals(actor.accountId())) {
      throw ApiException.badRequest("You cannot disable yourself. Ask another admin.");
    }
    String label = ReasonCodes.label("staff", reason.code());
    return approvals.ask(
        new Ask(
            AdminRemoval.TYPE,
            new Target("staff", id.toString()),
            null,
            new AdminRemoval.Values(id, actor.accountId(), reason.code(), reason.note()),
            shortened(reason.note() == null ? label : label + ": " + reason.note())));
  }

  /** The label comes before a note that can already have the full length. */
  private static String shortened(String text) {
    return text.substring(0, Math.min(text.length(), ReasonCodes.NOTE_MAX));
  }

  /** Urgent removal: one admin alone, at once, for 24 hours. */
  @Transactional
  public void suspend(UUID id, String code, String note) {
    Principal actor = StaffPeople.admin();
    Reason reason = Reasons.require(ReasonCodes.STAFF_REMOVAL, code, note);
    Instant now = clock.instant();
    Admins admins = ends.admins(now);
    admins.stillActs(actor.accountId());
    Account person = admins.find(id);
    if (id.equals(actor.accountId())) {
      throw ApiException.badRequest("You cannot suspend yourself.");
    }
    if (!person.mayAct(now)) {
      throw ApiException.conflict("This admin has no access already.");
    }
    suspensions
        .findFirstByAccountIdAndSuspendedByAndSuspendedAtAfterOrderBySuspendedAtDesc(
            id, actor.accountId(), now.minus(AdminSuspension.AGAIN_AFTER))
        .ifPresent(
            earlier -> {
              throw ApiException.conflict(
                  "You suspended this admin less than "
                      + AdminSuspension.AGAIN_AFTER.toDays()
                      + " days ago. You can do it again after "
                      + when(earlier.getSuspendedAt().plus(AdminSuspension.AGAIN_AFTER))
                      + ". Ask for the removal, or ask another admin.");
            });
    String before = person.state(now);
    AdminSuspension row =
        suspensions.save(
            new AdminSuspension(
                id, actor.accountId(), reason.code(), AuditFields.text(reason.note()), now));
    person.suspend(row.getUntil());
    ends.sessions(person, now);
    audit.write(
        AuditEntry.of("admin.suspend", "staff", id)
            .change("status", before, person.state(now))
            .change("suspendedUntil", null, row.getUntil().toString())
            .reason(reason.code(), reason.note())
            .mark(URGENT));
    StaffMails.Text mail =
        StaffMails.suspended(
            person.getDisplayName(),
            admins.find(actor.accountId()).getDisplayName(),
            ReasonCodes.label("staff", reason.code()),
            row.getUntil(),
            clock.zone());
    // The suspended admin gets it too: the account is not disabled.
    outbox.alertAdmins(mail.type(), mail.subject(), mail.body(), "staff", id);
  }

  /**
   * Only the admin who suspended somebody can take it back early, because that gives nobody more
   * power. The 7 days until the next time go on.
   */
  @Transactional
  public void lift(UUID id, String reasonRaw) {
    Principal actor = StaffPeople.admin();
    String reason = StaffPeople.reason(reasonRaw);
    Admins admins = ends.admins(clock.instant());
    admins.stillActs(actor.accountId());
    Account person = admins.find(id);
    if (!suspension(admins, person).getSuspendedBy().equals(actor.accountId())) {
      throw ApiException.forbidden("Only the admin who suspended this person can end it early.");
    }
    String before = person.state(admins.now());
    String until = person.getSuspendedUntil().toString();
    person.enable();
    audit.write(
        AuditEntry.of("admin.suspend_lift", "staff", id)
            .change("status", before, person.state(admins.now()))
            .change("suspendedUntil", until, null)
            .reason(reason));
    StaffMails.Text mail =
        StaffMails.lifted(
            person.getDisplayName(), admins.find(actor.accountId()).getDisplayName(), reason);
    outbox.alertAdmins(mail.type(), mail.subject(), mail.body(), "staff", id);
  }

  /** The one that runs now. */
  private AdminSuspension suspension(Admins admins, Account person) {
    if (!person.suspended(admins.now())) {
      throw ApiException.conflict(ENDED);
    }
    return suspensions.findFirstByAccountIdOrderBySuspendedAtDesc(person.getId()).orElseThrow();
  }

  /** A third admin makes the urgent removal final. */
  @Transactional
  public void confirmSuspension(UUID id) {
    Principal actor = StaffPeople.admin();
    Admins admins = ends.admins(clock.instant());
    admins.stillActs(actor.accountId());
    finish(admins, id, actor.accountId(), audit::write);
  }

  /** The person who controls the server takes the place of the third admin. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void confirmByServer(Admins admins, UUID id) {
    if (admins.activeWithout(id).isEmpty()) {
      throw ApiException.conflict(AccessEnds.LAST);
    }
    finish(admins, id, null, audit::system);
  }

  private void finish(Admins admins, UUID id, UUID by, Consumer<AuditEntry> rows) {
    Instant now = admins.now();
    Account person = admins.find(id);
    AdminSuspension row = suspension(admins, person);
    if (row.getSuspendedBy().equals(by)) {
      throw ApiException.forbidden("You suspended this admin, so another admin must confirm it.");
    }
    row.confirm(by, now);
    ends.disable(
        person,
        by == null ? admins.activeWithout(id).get(0).getId() : by,
        now,
        new Reason(row.getReasonCode(), row.getNote()),
        AuditEntry.of(AdminRemoval.TYPE, "staff", id).mark(URGENT),
        rows);
    ends.tellRemoved(
        person,
        by == null
            ? "The person who controls the server confirmed the suspension."
            : "A second admin confirmed the suspension.");
  }

  private static boolean admin(Account person) {
    return "admin".equals(person.getAccountType());
  }

  /** One staff member, or an admin together with all the others. */
  private Account locked(UUID id, Principal actor, Instant now) {
    if (!accounts.existsByIdAndAccountType(id, "admin")) {
      return staff(id);
    }
    Admins admins = ends.admins(now);
    admins.stillActs(actor.accountId());
    return admins.find(id);
  }

  private Account staff(UUID id) {
    return accounts
        .lockById(id)
        .filter(Account::platform)
        .orElseThrow(() -> ApiException.notFound("Account was not found"));
  }

  private String when(Instant at) {
    return WHEN.format(at.atZone(clock.zone()));
  }
}
