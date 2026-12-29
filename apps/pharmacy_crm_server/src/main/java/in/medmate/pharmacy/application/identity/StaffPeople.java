package in.medmate.pharmacy.application.identity;

import com.fasterxml.jackson.annotation.JsonInclude;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.IdentityCommits.SendLimit;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.application.support.SupportEvents;
import in.medmate.pharmacy.application.teamchat.TeamChatEvents;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.AuditRules;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AdminSuspension;
import in.medmate.pharmacy.domain.identity.EmailAddresses;
import in.medmate.pharmacy.domain.identity.PageRules;
import in.medmate.pharmacy.domain.identity.PharmacistRegistration;
import in.medmate.pharmacy.domain.identity.PhoneNumbers;
import in.medmate.pharmacy.domain.identity.StaffMails;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.identity.StaffRules;
import in.medmate.pharmacy.domain.identity.StaffSubtypeRow;
import in.medmate.pharmacy.domain.messages.MessageRules;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.AdminSuspensionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacistRegistrationRepository;
import in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.text.Masked;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The people of MedMate: who they are, what they may do, and which work and devices they have. */
@Service
public class StaffPeople {

  private static final Set<String> STATES =
      Set.of("", "invited", "active", "suspended", "disabled");
  private static final String PHARMACIST = "pharmacist";

  /** So many people one admin can add within 15 minutes, because each one gets an email. */
  private static final int INVITES = 30;

  /**
   * @param phone masked, see {@link #number}
   * @param lastSignInAt null when nobody signed in since this is stored
   * @param createdBy null for an account from before this was stored
   */
  public record Row(
      UUID id,
      String displayName,
      String phone,
      String accountType,
      List<String> roles,
      String state,
      Instant suspendedUntil,
      Instant lastSignInAt,
      Instant createdAt,
      String createdBy,
      Registered registration) {}

  /**
   * @param state {@code valid}, {@code ends_soon} or {@code ended}
   */
  public record Registered(String state, LocalDate validUntil) {}

  public record Rows(List<Row> rows, int page, int size, long total) {}

  /**
   * Name and time are null for a session from before they were stored.
   *
   * @param current the device that asks. It names no id, because nobody needs one
   */
  public record Device(String name, Instant signedInAt, boolean current) {}

  public record Suspension(
      UUID byId, String by, Instant at, Instant until, String reason, String note) {}

  public record Registration(
      String number, String council, LocalDate validUntil, String state, Instant recordedAt) {}

  /**
   * @param suspendUntil when a suspension would end that starts now, by the clock of the server
   * @param suspendAgainAt when the reader can suspend this admin again, null when that is now
   * @param email masked, null without any address
   * @param removalId the request to remove this admin that waits for a second person
   * @param enableId the same for a request to enable this admin again
   * @param recoveryCodes how many are left, only for an admin
   */
  public record Person(
      Instant suspendUntil,
      Instant suspendAgainAt,
      Row person,
      String email,
      boolean emailConfirmed,
      OpenWork.Work work,
      List<Device> devices,
      Suspension suspension,
      UUID removalId,
      UUID enableId,
      Registration registration,
      @JsonInclude(JsonInclude.Include.NON_NULL) Integer recoveryCodes) {}

  public record FullNumber(String value) {}

  private final AccountRepository accounts;
  private final StaffSubtypeRepository subtypes;
  private final RefreshSessionRepository sessions;
  private final AdminSuspensionRepository suspensions;
  private final PharmacistRegistrationRepository registrations;
  private final RecoveryCodeRepository codes;
  private final OpenWork work;
  private final Approvals approvals;
  private final IdentityCommits commits;
  private final Outbox outbox;
  private final SupportEvents events;
  private final TeamChatEvents chat;
  private final HealthAccessLog access;
  private final StaffAudit audit;
  private final AppClock clock;

  public StaffPeople(
      AccountRepository accounts,
      StaffSubtypeRepository subtypes,
      RefreshSessionRepository sessions,
      AdminSuspensionRepository suspensions,
      PharmacistRegistrationRepository registrations,
      RecoveryCodeRepository codes,
      OpenWork work,
      Approvals approvals,
      IdentityCommits commits,
      Outbox outbox,
      SupportEvents events,
      TeamChatEvents chat,
      HealthAccessLog access,
      StaffAudit audit,
      AppClock clock) {
    this.accounts = accounts;
    this.subtypes = subtypes;
    this.sessions = sessions;
    this.suspensions = suspensions;
    this.registrations = registrations;
    this.codes = codes;
    this.work = work;
    this.approvals = approvals;
    this.commits = commits;
    this.outbox = outbox;
    this.events = events;
    this.chat = chat;
    this.access = access;
    this.audit = audit;
    this.clock = clock;
  }

  // shortcut: reads every MedMate account for one page, filter in SQL when there are thousands
  @Transactional(readOnly = true)
  public Rows list(String stateRaw, String roleRaw, String pageRaw, String sizeRaw) {
    reader();
    String state = AuditRules.filter(stateRaw);
    String role = AuditRules.filter(roleRaw);
    PageRules.Page window = PageRules.parse(pageRaw, sizeRaw);
    if (!STATES.contains(state)
        || !(role.isEmpty() || "admin".equals(role) || StaffRules.SUBTYPES.contains(role))
        || window == null) {
      throw ApiException.badRequest("State, role or page is not valid");
    }
    List<Row> rows =
        rows().stream()
            .filter(row -> state.isEmpty() || state.equals(row.state()))
            .filter(
                row ->
                    role.isEmpty() || role.equals(row.accountType()) || row.roles().contains(role))
            .toList();
    int from = Math.min((window.page() - 1) * window.size(), rows.size());
    return new Rows(
        rows.subList(from, Math.min(from + window.size(), rows.size())),
        window.page(),
        window.size(),
        rows.size());
  }

  private List<Row> rows() {
    List<Account> all = accounts.platform();
    Map<UUID, String> names = new HashMap<>();
    all.forEach(account -> names.put(account.getId(), account.getDisplayName()));
    Map<UUID, List<String>> roles =
        subtypes.findAll().stream()
            .collect(
                Collectors.groupingBy(
                    StaffSubtypeRow::getAccountId,
                    Collectors.mapping(StaffSubtypeRow::getSubtype, Collectors.toList())));
    Map<UUID, PharmacistRegistration> registered = new HashMap<>();
    registrations.findAll().forEach(row -> registered.put(row.getAccountId(), row));
    return all.stream()
        .map(
            account ->
                row(
                    account,
                    roles.getOrDefault(account.getId(), List.of()),
                    names.get(account.getCreatedBy()),
                    registered.get(account.getId())))
        .sorted(
            Comparator.comparing(
                    Row::displayName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(Row::id))
        .toList();
  }

  private Row row(
      Account account, List<String> roles, String createdBy, PharmacistRegistration registration) {
    Instant now = clock.instant();
    return new Row(
        account.getId(),
        account.getDisplayName(),
        Masked.tail(account.getPhone()),
        account.getAccountType(),
        roles.stream().sorted().toList(),
        account.state(now),
        account.suspended(now) ? account.getSuspendedUntil() : null,
        account.getLastSignInAt(),
        account.getCreatedAt(),
        createdBy,
        registration == null
            ? null
            : new Registered(registration.state(clock.today()), registration.getValidUntil()));
  }

  @Transactional(readOnly = true)
  public Person person(UUID id) {
    reader();
    return view(platform(id));
  }

  private Person view(Account account) {
    UUID id = account.getId();
    PharmacistRegistration registration = registrations.findById(id).orElse(null);
    String address = account.getEmail() == null ? account.getProposedEmail() : account.getEmail();
    Instant now = clock.instant();
    return new Person(
        now.plus(AdminSuspension.LASTS),
        suspensions
            .findFirstByAccountIdAndSuspendedByAndSuspendedAtAfterOrderBySuspendedAtDesc(
                id, CurrentPrincipal.require().accountId(), now.minus(AdminSuspension.AGAIN_AFTER))
            .map(earlier -> earlier.getSuspendedAt().plus(AdminSuspension.AGAIN_AFTER))
            .orElse(null),
        row(account, roles(id), name(account.getCreatedBy()), registration),
        address == null ? null : MessageRules.masked(address),
        account.getEmail() != null,
        work.of(id),
        sessions.live(id, now).stream()
            .map(
                row ->
                    new Device(
                        row.device().name(),
                        row.device().signedInAt(),
                        row.getFamilyId().equals(CurrentPrincipal.require().session())))
            .toList(),
        suspension(account),
        waiting(AdminRemoval.TYPE, id),
        waiting(AdminEnable.TYPE, id),
        registration == null
            ? null
            : new Registration(
                registration.getNumber(),
                registration.getCouncil(),
                registration.getValidUntil(),
                registration.state(clock.today()),
                registration.getRecordedAt()),
        "admin".equals(account.getAccountType()) ? codes.countByAccountId(id) : null);
  }

  private UUID waiting(String type, UUID id) {
    return approvals.waitingFor(type, new Target("staff", id.toString())).orElse(null);
  }

  private Suspension suspension(Account account) {
    if (!account.suspended(clock.instant())) {
      return null;
    }
    return suspensions
        .findFirstByAccountIdOrderBySuspendedAtDesc(account.getId())
        .map(
            row ->
                new Suspension(
                    row.getSuspendedBy(),
                    name(row.getSuspendedBy()),
                    row.getSuspendedAt(),
                    row.getUntil(),
                    ReasonCodes.label("staff", row.getReasonCode()),
                    row.getNote()))
        .orElseThrow();
  }

  /** ACC-2. */
  @Transactional
  public Person create(String phoneRaw, String nameRaw, String emailRaw, List<String> subtypesRaw) {
    Principal admin = admin();
    String phone = phone(phoneRaw);
    String name = name(nameRaw);
    String email = email(emailRaw);
    List<String> roles = roles(subtypesRaw);
    if (!commits.admit(new SendLimit("invite:" + admin.accountId(), INVITES), clock.instant())) {
      throw ApiException.tooManyRequests("Too many people were added. Try again in 15 minutes.");
    }
    if (AdminCreation.taken(accounts, phone)) {
      throw ApiException.conflict(AdminCreation.TAKEN);
    }
    Account account =
        Account.invite(
            UUID.randomUUID(), phone, "staff", name, email, admin.accountId(), clock.instant());
    try {
      accounts.saveAndFlush(account);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict(AdminCreation.TAKEN);
    }
    replace(account.getId(), roles);
    audit.write(
        AuditEntry.of("staff.create", "staff", account.getId())
            .change("displayName", null, name)
            .change("phone", null, phone)
            .change("roles", null, roles));
    StaffMails.Text mail = StaffMails.welcome(false, phone);
    outbox.email(
        new Outbox.Email(
            mail.type(), email, phone, mail.subject(), mail.body(), "staff", account.getId()));
    tellAccess(account, "added");
    return view(account);
  }

  /** Every admin hears who let somebody in, because one admin alone can do that. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void tellAccess(Account person, String how) {
    StaffMails.Text mail =
        StaffMails.access(
            person.getDisplayName(),
            name(CurrentPrincipal.require().accountId()),
            how,
            roles(person.getId()),
            person.getAccountType().equals("admin"));
    outbox.alertAdmins(mail.type(), mail.subject(), mail.body(), "staff", person.getId());
  }

  /**
   * ACC-3, and the name of a person. The new rights count from the next request on.
   *
   * @param subtypesRaw null leaves the roles as they are. An admin has every right already and can
   *     only be a pharmacist too
   */
  @Transactional
  public Person change(UUID id, String nameRaw, List<String> subtypesRaw, String reasonRaw) {
    Principal admin = admin();
    Account account =
        accounts
            .lockById(id)
            .filter(Account::platform)
            .orElseThrow(() -> ApiException.notFound("Account was not found"));
    String oldName = account.getDisplayName();
    List<String> oldRoles = roles(id);
    List<String> newRoles = subtypesRaw == null ? oldRoles : roles(account, subtypesRaw);
    boolean rolesChange = !newRoles.equals(oldRoles);
    if (rolesChange && id.equals(admin.accountId())) {
      throw ApiException.badRequest("You cannot change your own roles. Ask another admin.");
    }
    String reason = rolesChange ? reason(reasonRaw) : null;
    if (nameRaw != null) {
      account.setDisplayName(name(nameRaw));
    }
    String newName = account.getDisplayName();
    if (rolesChange) {
      replace(id, newRoles);
      // A live connection keeps the rights of the moment it was opened.
      events.signedOut(id);
      chat.signedOut(id);
    }
    audit.write(
        AuditEntry.of(rolesChange ? "staff.roles" : "staff.change", "staff", id)
            .change("displayName", oldName, newName)
            .change("roles", oldRoles, newRoles)
            .reason(reason));
    if (!oldRoles.containsAll(newRoles)) {
      tellAccess(account, "given a new role");
    }
    return view(accounts.findById(id).orElseThrow());
  }

  /** The full phone number. Every other answer holds the last characters only. */
  @Transactional
  public FullNumber number(UUID id, String reasonRaw) {
    access.guard(
        HealthAccess.STAFF_NUMBER, null, id.toString(), HealthAccess.asked("phone"), this::reader);
    String reason = reason(reasonRaw);
    Account account = platform(id);
    access.viewed(HealthAccess.STAFF_NUMBER, id, id.toString(), "phone", reason);
    return new FullNumber(account.getPhone());
  }

  /**
   * The number that somebody typed for a new admin. The person who approves compares it with the
   * new admin, because whoever holds it gets in.
   */
  @Transactional
  public FullNumber askedNumber(UUID requestId, String reasonRaw) {
    access.guard(
        HealthAccess.STAFF_NUMBER,
        null,
        requestId.toString(),
        HealthAccess.asked("phone"),
        StaffPeople::admin);
    String reason = reason(reasonRaw);
    String phone =
        approvals
            .values(requestId, AdminCreation.TYPE)
            .orElseThrow(() -> ApiException.notFound("Request was not found"))
            .path("phone")
            .asText();
    access.viewed(HealthAccess.STAFF_NUMBER, null, requestId.toString(), "phone", reason);
    return new FullNumber(phone);
  }

  private Account platform(UUID id) {
    return accounts
        .findById(id)
        .filter(Account::platform)
        .orElseThrow(() -> ApiException.notFound("Account was not found"));
  }

  private String name(UUID id) {
    return id == null ? null : accounts.findById(id).map(Account::getDisplayName).orElse(null);
  }

  private List<String> roles(UUID id) {
    return subtypes.findByAccountId(id).stream().map(StaffSubtypeRow::getSubtype).sorted().toList();
  }

  private static List<String> roles(Account account, List<String> raw) {
    if (!"admin".equals(account.getAccountType())) {
      return roles(raw);
    }
    if (!List.of().equals(raw) && !List.of(PHARMACIST).equals(raw)) {
      throw ApiException.badRequest("An admin can only have the role Pharmacist as well.");
    }
    return raw;
  }

  private static List<String> roles(List<String> raw) {
    String problem = StaffRules.subtypesProblem(raw);
    if (problem != null) {
      throw ApiException.badRequest(problem);
    }
    return StaffRules.distinct(raw).stream().sorted().toList();
  }

  private void replace(UUID id, List<String> roles) {
    subtypes.deleteByAccountId(id);
    subtypes.flush();
    roles.forEach(role -> subtypes.save(new StaffSubtypeRow(UUID.randomUUID(), id, role)));
  }

  private Principal reader() {
    Principal actor = CurrentPrincipal.require();
    if (!StaffRight.STAFF_READ.allows(actor)) {
      throw ApiException.forbidden("Platform staff cannot be read");
    }
    return actor;
  }

  /** Shared by everything that changes a MedMate person. */
  static Principal admin() {
    Principal actor = CurrentPrincipal.require();
    if (!StaffRight.STAFF_ACT.allows(actor)) {
      throw ApiException.forbidden("Only an admin can manage platform staff");
    }
    return actor;
  }

  static String phone(String raw) {
    String phone = PhoneNumbers.normalize(raw);
    if (phone == null) {
      throw ApiException.badRequest("Enter an Indian mobile number");
    }
    return phone;
  }

  static String name(String raw) {
    String name = StaffRules.displayName(raw);
    if (name == null) {
      throw ApiException.badRequest("Display name is required");
    }
    return name;
  }

  static String email(String raw) {
    String email = EmailAddresses.clean(raw);
    if (email == null) {
      throw ApiException.badRequest("Enter a valid email address.");
    }
    return email;
  }

  static String reason(String raw) {
    try {
      return AuditRules.reason(raw);
    } catch (AuditRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
