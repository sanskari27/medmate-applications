package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.IdentityCommits;
import in.medmate.pharmacy.application.identity.IdentityCommits.SendLimit;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.AuthRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.domain.riders.RiderBankChange;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.riders.RiderBankChangeRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** New payout details of a rider wait here until somebody has called the rider. */
@Service
public class RiderBankHold {

  static final String DECIDED = "This change is not on hold any more. Reload the page.";

  /** The type in the send log. Its rows also say which addresses were replaced, and when. */
  static final String EMAIL_CHANGED = "rider_email_changed";

  private static final Duration REPLACED_FOR = Duration.ofDays(7);

  /** The oldest ones, so that a thief cannot push out the first address with many changes. */
  private static final int REPLACED_MOST = 5;

  private static final String NEW_ADDRESS =
      "The email address of your MedMate rider account was changed, so messages about your payouts"
          + " go to another address. If you did not change it, contact MedMate support now.";

  private final RiderBankChangeRepository changes;
  private final RiderProfileRepository profiles;
  private final AccountRepository accounts;
  private final Outbox outbox;
  private final SentMessageRepository messages;
  private final Notices notices;
  private final IdentityCommits commits;
  private final StaffAudit audit;
  private final AppClock clock;
  private final StaffAuditRepository staffLog;
  private final CustomerOrderRepository orders;

  public RiderBankHold(
      RiderBankChangeRepository changes,
      RiderProfileRepository profiles,
      AccountRepository accounts,
      Outbox outbox,
      SentMessageRepository messages,
      Notices notices,
      IdentityCommits commits,
      StaffAudit audit,
      AppClock clock,
      StaffAuditRepository staffLog,
      CustomerOrderRepository orders) {
    this.changes = changes;
    this.profiles = profiles;
    this.accounts = accounts;
    this.outbox = outbox;
    this.messages = messages;
    this.notices = notices;
    this.commits = commits;
    this.audit = audit;
    this.clock = clock;
    this.staffLog = staffLog;
    this.orders = orders;
  }

  /**
   * Call it after the rider saved the profile, with the row still locked.
   *
   * @param before the payout details that stood in the profile
   * @param email the address that stood in the profile
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void saved(RiderProfile profile, RiderBank before, String email, boolean approved) {
    UUID rider = profile.getAccountId();
    RiderBankChange earlier = waiting(rider).orElse(null);
    // While a change waits, the confirmed details are the ones from before it.
    RiderBank old = earlier == null ? before : earlier.old();
    // Before the approval nobody has checked the person, and any address can stand here. A rider
    // who was stopped later still has an owner who must hear that somebody took over the account.
    if (email != null
        && !email.equalsIgnoreCase(profile.getEmail())
        && (approved || approvedBefore(rider))
        && admit("rider-email:" + rider)) {
      String phone = accounts.findById(rider).orElseThrow().getPhone();
      send(rider, phone, EMAIL_CHANGED, email, "Your email address was changed", NEW_ADDRESS);
    }
    RiderBank after = profile.bank();
    if (after == null || after.equals(before)) {
      return;
    }
    if (earlier != null) {
      earlier.close(RiderBankChange.REPLACED, null, clock.instant());
      changes.flush();
    }
    if (after.equals(old)) {
      return;
    }
    Account account = accounts.findById(rider).orElseThrow();
    String phone = earlier == null ? account.getPhone() : earlier.getPhone();
    RiderBankChange change =
        changes.save(new RiderBankChange(rider, after, old, phone, clock.instant()));
    // During the first registration nobody can have been paid yet, so there is nothing to warn of.
    if (old != null || approved) {
      tell(
          change,
          admit("rider-bank:" + rider) ? addresses(rider, email) : Set.of(),
          "Your payout details were changed",
          "Your payout details were changed. MedMate will call you on your registered number before"
              + " it pays to the new details. If you did not change them, contact MedMate support"
              + " now.");
    }
  }

  private boolean approvedBefore(UUID rider) {
    // Somebody who delivered was approved, also when that was before the log existed.
    return staffLog.riderApproved(rider.toString())
        || orders.existsByRiderAccountIdAndStatusIn(rider, Set.of(OrderRules.DELIVERED));
  }

  /** The change that nobody has decided yet. */
  public Optional<RiderBankChange> waiting(UUID rider) {
    return changes.findByAccountIdAndState(rider, RiderBankChange.WAITING);
  }

  /** APR-6: somebody called the old number, and the rider said that the change is right. */
  @Transactional
  public void confirm(UUID rider, UUID id, String reasonRaw) {
    Principal actor = RiderHttp.staff(StaffRight.RIDER_BANK_ACT);
    String reason = RiderHttp.viewReason(reasonRaw);
    profile(rider);
    RiderBankChange change = open(rider, id);
    change.close(RiderBankChange.CONFIRMED, actor.accountId(), clock.instant());
    audit.write(entry("bank.confirm", change, RiderBankChange.CONFIRMED).reason(reason));
  }

  /** APR-7: the old details stand in the profile again. */
  @Transactional
  public void refuse(UUID rider, UUID id, String reasonRaw) {
    Principal actor = RiderHttp.staff(StaffRight.RIDER_BANK_ACT);
    String reason = RiderHttp.viewReason(reasonRaw);
    RiderProfile profile = profile(rider);
    RiderBankChange change = open(rider, id);
    change.close(RiderBankChange.REFUSED, actor.accountId(), clock.instant());
    profile.restore(change.old(), clock.instant());
    audit.write(entry("bank.refuse", change, RiderBankChange.REFUSED).reason(reason));
    tell(
        change,
        addresses(rider, profile.getEmail()),
        "Your new payout details were not accepted",
        change.old() == null
            ? "MedMate did not accept your payout details. Add them again in the app, or contact"
                + " MedMate support."
            : "MedMate did not accept your new payout details. Your earlier details stay in use."
                + " Contact MedMate support if you have questions.");
  }

  /** As many emails as codes to one phone. The message in the app comes in any case. */
  private boolean admit(String key) {
    return commits.admit(new SendLimit(key, AuthRules.PHONE_SEND_CAP), clock.instant());
  }

  private void send(
      UUID rider, String phone, String type, String address, String title, String text) {
    outbox.email(new Outbox.Email(type, address, phone, title, text, "rider", rider));
  }

  private RiderProfile profile(UUID rider) {
    return profiles.lock(rider).orElseThrow(() -> ApiException.notFound(RiderRules.NOT_FOUND));
  }

  private RiderBankChange open(UUID rider, UUID id) {
    RiderBankChange change =
        changes
            .findByIdAndAccountId(id, rider)
            .orElseThrow(() -> ApiException.notFound("Bank change was not found"));
    if (!RiderBankChange.WAITING.equals(change.getState())) {
      throw ApiException.conflict(DECIDED);
    }
    return change;
  }

  private static AuditEntry entry(String action, RiderBankChange change, String state) {
    return AuditEntry.of(action, "rider", change.getAccountId())
        .change("bankChange", RiderBankChange.WAITING, state)
        .change(fields(change.old()), fields(change.fresh()));
  }

  /** The log keeps the last characters of the numbers only. */
  private static Map<String, Object> fields(RiderBank bank) {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("accountNumber", bank == null ? null : bank.accountNumber());
    fields.put("upiId", bank == null ? null : bank.upiId());
    return fields;
  }

  /**
   * A thief can change the address first and the bank details later, so the replaced addresses get
   * the message too.
   */
  private Set<String> addresses(UUID rider, String email) {
    Set<String> addresses = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    addresses.addAll(
        messages.addresses(
            EMAIL_CHANGED,
            rider.toString(),
            clock.instant().minus(REPLACED_FOR),
            Limit.of(REPLACED_MOST)));
    // Without an address the send log shows a failed message, so that staff see it. A saved address
    // can be replaced and never removed, so a rider without one has no replaced ones either.
    addresses.add(email == null ? "" : email);
    return addresses;
  }

  /** The text holds no number, because the phone or the mailbox can be in wrong hands. */
  private void tell(RiderBankChange change, Set<String> addresses, String title, String text) {
    UUID rider = change.getAccountId();
    addresses.forEach(
        address -> send(rider, change.getPhone(), "rider_bank_change", address, title, text));
    notices.send(
        new Notice(rider, Audience.RIDER, "rider_bank_change", title, text, rider.toString()));
  }
}
