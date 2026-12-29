package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.application.support.SupportEvents;
import in.medmate.pharmacy.application.teamchat.TeamChatEvents;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffMails;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** How the access of a MedMate person ends. Every way that ends it comes through here. */
@Component
class AccessEnds {

  static final String LAST =
      "This is the last active admin, so the account cannot be disabled. Add another admin first.";
  static final String NO_ADMIN = "Admin was not found";

  /** Every admin, locked, so nobody can become or stop being one until the transaction ends. */
  record Admins(List<Account> all, Instant now) {

    Account find(UUID id) {
      return all.stream()
          .filter(admin -> admin.getId().equals(id))
          .findFirst()
          .orElseThrow(() -> ApiException.notFound(NO_ADMIN));
    }

    /**
     * The admins who can act now, without this one. Somebody who never signed in does not count,
     * because the phone number can be wrong.
     */
    List<Account> activeWithout(UUID id) {
      return all.stream()
          .filter(admin -> admin.mayAct(now) && !admin.isInvited() && !admin.getId().equals(id))
          .toList();
    }

    /** Two admins can act against each other at the same moment. The second one is too late. */
    void stillActs(UUID id) {
      if (all.stream().noneMatch(admin -> admin.getId().equals(id) && admin.mayAct(now))) {
        throw ApiException.unauthorized("Session was not accepted.");
      }
    }
  }

  private final AccountRepository accounts;
  private final RefreshSessionRepository sessions;
  private final RecoveryCodeRepository codes;
  private final OpenWork work;
  private final SupportEvents events;
  private final TeamChatEvents chat;
  private final Outbox outbox;

  AccessEnds(
      AccountRepository accounts,
      RefreshSessionRepository sessions,
      RecoveryCodeRepository codes,
      OpenWork work,
      SupportEvents events,
      TeamChatEvents chat,
      Outbox outbox) {
    this.accounts = accounts;
    this.sessions = sessions;
    this.codes = codes;
    this.work = work;
    this.events = events;
    this.chat = chat;
    this.outbox = outbox;
  }

  /** Call it before the transaction reads any account. */
  @Transactional(propagation = Propagation.MANDATORY)
  public Admins admins(Instant now) {
    return new Admins(accounts.lockAdmins(), now);
  }

  /**
   * Ends every refresh session, access token and live connection. Change the account before,
   * because afterwards it is no longer tracked.
   *
   * @param person locked
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void sessions(Account person, Instant now) {
    person.endTokens();
    sessions.revokeAll(person.getId(), now);
    events.signedOut(person.getId());
    chat.signedOut(person.getId());
  }

  /**
   * For another admin who lost a phone or left a browser open: whoever used it can have made codes
   * for later.
   *
   * @return how many there were
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public int codes(UUID id) {
    return codes.deleteAll(id);
  }

  /**
   * @param person locked
   * @param to gets the work that has no queue
   * @param entry the row of this action. The state and the reason are added here
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void disable(
      Account person,
      UUID to,
      Instant now,
      Reason reason,
      AuditEntry entry,
      Consumer<AuditEntry> audit) {
    String before = person.state(now);
    person.setDisabled(true);
    // Whoever lost the phone can have lost the codes too. After "Enable" new ones are needed.
    codes.deleteAll(person.getId());
    sessions(person, now);
    audit.accept(
        entry.change("status", before, person.state(now)).reason(reason.code(), reason.note()));
    work.release(person, to, audit);
  }

  /** Every admin hears who became an admin or stopped being one. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void tell(Account person, String what, String how) {
    StaffMails.Text mail = StaffMails.changed(person.getDisplayName(), what, how);
    outbox.alertAdmins(mail.type(), mail.subject(), mail.body(), "staff", person.getId());
  }

  /** An alert skips a disabled account, so the person who was removed gets an own message. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void tellRemoved(Account person, String how) {
    tell(person, "is no longer an admin", how);
    if (person.getEmail() == null) {
      return;
    }
    StaffMails.Text mail = StaffMails.removed();
    outbox.email(
        new Outbox.Email(
            mail.type(),
            person.getEmail(),
            person.getPhone(),
            mail.subject(),
            mail.body(),
            "staff",
            person.getId()));
  }
}
