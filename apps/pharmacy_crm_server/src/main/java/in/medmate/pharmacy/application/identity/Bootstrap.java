package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.AccessEnds.Admins;
import in.medmate.pharmacy.application.identity.IdentityCommits.SendLimit;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * For the person who controls the server and knows the token in its settings: the first admin, the
 * way back when no admin can sign in, and the second voice about a suspension.
 */
@Service
public class Bootstrap {

  private static final int TRIES = 10;
  private static final String CONFIRM = "confirm_suspension";

  /**
   * @param result {@code created}, {@code enabled}, {@code unchanged} or {@code removed}
   */
  public record Result(UUID accountId, boolean created, String result) {}

  private final AccountRepository accounts;
  private final AccessEnds ends;
  private final StaffAccess access;
  private final IdentityCommits commits;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;
  private final String token;

  public Bootstrap(
      AccountRepository accounts,
      AccessEnds ends,
      StaffAccess access,
      IdentityCommits commits,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock,
      @Value("${app.security.bootstrap-token:}") String token) {
    this.accounts = accounts;
    this.ends = ends;
    this.access = access;
    this.commits = commits;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
    this.token = token;
  }

  /**
   * @param action null or {@code enable}, or {@code confirm_suspension}
   */
  public Result run(String authorization, String phoneRaw, String action, String clientIp) {
    if (token.isBlank()) {
      // As for any other address that does not exist.
      throw ApiException.notFound("That address does not exist.");
    }
    // Counted in its own transaction, so that a refused try stays counted.
    if (!commits.admit(new SendLimit("bootstrap:" + clientIp, TRIES), clock.instant())) {
      throw ApiException.tooManyRequests("Too many tries. Try again in 15 minutes.");
    }
    if (!BootstrapTokens.matches(token, authorization)) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
    String phone = StaffPeople.phone(phoneRaw);
    if (CONFIRM.equals(action)) {
      return transactions.execute(state -> confirm(phone));
    }
    if (action != null && !"enable".equals(action)) {
      throw ApiException.badRequest("Action must be enable or confirm_suspension.");
    }
    return transactions.execute(state -> enable(phone));
  }

  private Result enable(String phone) {
    Admins admins = ends.admins(clock.instant());
    if (!admins.activeWithout(null).isEmpty()) {
      throw ApiException.conflict(
          "An admin can sign in, so this route is closed. Ask that admin in the portal.");
    }
    Account person =
        admins.all().stream()
            .filter(admin -> admin.getPhone().equals(phone))
            .findFirst()
            .orElse(null);
    if (person == null) {
      return create(phone);
    }
    if (person.mayAct(admins.now())) {
      return new Result(person.getId(), false, "unchanged");
    }
    String before = person.state(admins.now());
    person.enable();
    ends.sessions(person, admins.now());
    audit.system(
        AuditEntry.of("staff.enable", "staff", person.getId())
            .change("status", before, person.state(admins.now())));
    ends.tell(person, "is an admin again", HOW);
    return new Result(person.getId(), false, "enabled");
  }

  private static final String HOW =
      "No admin could sign in, so the person who controls the server did this with the token.";

  private Result create(String phone) {
    Account person =
        Account.invite(UUID.randomUUID(), phone, "admin", null, null, null, clock.instant());
    try {
      accounts.saveAndFlush(person);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict("A staff account already exists for this phone");
    }
    audit.system(
        AuditEntry.of(AdminCreation.TYPE, "staff", person.getId()).change("phone", null, phone));
    ends.tell(person, "is an admin now", HOW);
    return new Result(person.getId(), true, "created");
  }

  private Result confirm(String phone) {
    Admins admins = ends.admins(clock.instant());
    Account person =
        admins.all().stream()
            .filter(admin -> admin.getPhone().equals(phone))
            .findFirst()
            .orElseThrow(() -> ApiException.notFound(AccessEnds.NO_ADMIN));
    access.confirmByServer(admins, person.getId());
    return new Result(person.getId(), false, "removed");
  }
}
