package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "account")
// Somebody who saves a name must not write back a block, a phone number or an email address.
@DynamicUpdate
public class Account {

  @Id private UUID id;

  @Column(nullable = false, length = 20)
  private String phone;

  @Column(name = "account_type", nullable = false, length = 20)
  private String accountType;

  @Column(name = "display_name", length = 80)
  private String displayName;

  @Column(nullable = false)
  private boolean disabled;

  /** Only staff and admins have one, and only after they confirmed it. */
  @Column(length = 254)
  private String email;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(nullable = false)
  private boolean invited;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "last_sign_in_at")
  private Instant lastSignInAt;

  @Column(name = "suspended_until")
  private Instant suspendedUntil;

  @Column(name = "session_epoch", nullable = false)
  private int sessionEpoch;

  @Column(name = "proposed_email", length = 254)
  private String proposedEmail;

  protected Account() {}

  public Account(UUID id, String phone, String accountType, String displayName, Instant createdAt) {
    this.id = id;
    this.phone = phone;
    this.accountType = accountType;
    this.displayName = displayName;
    this.createdAt = createdAt;
  }

  /**
   * Somebody of MedMate who was added and did not sign in yet.
   *
   * @param email what the admin typed, not confirmed. Null from the bootstrap route
   * @param by null from the bootstrap route
   */
  public static Account invite(
      UUID id,
      String phone,
      String accountType,
      String displayName,
      String email,
      UUID by,
      Instant now) {
    Account account = new Account(id, phone, accountType, displayName, now);
    account.invited = true;
    account.proposedEmail = email;
    account.createdBy = by;
    return account;
  }

  /**
   * The one place that decides if this person may do anything now. Every way in asks it: the filter
   * of each request, the SMS code, the PIN, the refresh, the recovery code and the live connection.
   */
  public boolean mayAct(Instant now) {
    return !disabled && !suspended(now);
  }

  /** Access returns by the clock, so nothing has to run at the end of the 24 hours. */
  public boolean suspended(Instant now) {
    return !disabled && suspendedUntil != null && now.isBefore(suspendedUntil);
  }

  public String state(Instant now) {
    if (disabled) {
      return "disabled";
    }
    if (suspended(now)) {
      return "suspended";
    }
    return invited ? "invited" : "active";
  }

  /** MedMate staff and admins. Only they have a state, sessions that end, and a last sign-in. */
  public boolean platform() {
    return "admin".equals(accountType) || "staff".equals(accountType);
  }

  public void signedIn(Instant now) {
    this.lastSignInAt = now;
    this.invited = false;
  }

  public void suspend(Instant until) {
    this.suspendedUntil = until;
  }

  public void enable() {
    this.disabled = false;
    this.suspendedUntil = null;
  }

  /** Every access token that was issued before stops at its next request. */
  public void endTokens() {
    this.sessionEpoch += 1;
  }

  public UUID getId() {
    return id;
  }

  public String getPhone() {
    return phone;
  }

  public String getAccountType() {
    return accountType;
  }

  public String getDisplayName() {
    return displayName;
  }

  public boolean isDisabled() {
    return disabled;
  }

  public String getEmail() {
    return email;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public boolean isInvited() {
    return invited;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public Instant getLastSignInAt() {
    return lastSignInAt;
  }

  public Instant getSuspendedUntil() {
    return suspendedUntil;
  }

  public int getSessionEpoch() {
    return sessionEpoch;
  }

  public String getProposedEmail() {
    return proposedEmail;
  }

  /** The phone is freed, so the same person can sign up again as somebody new. */
  public void erase() {
    releasePhone();
    this.displayName = null;
    this.disabled = true;
  }

  public void releasePhone() {
    this.phone = "deleted-" + id.toString().replace("-", "").substring(0, 12);
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  /** The person has confirmed it. */
  public void setEmail(String email) {
    this.email = email;
    this.proposedEmail = null;
  }

  public void setDisabled(boolean disabled) {
    this.disabled = disabled;
  }
}
