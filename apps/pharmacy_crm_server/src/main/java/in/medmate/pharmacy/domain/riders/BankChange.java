package in.medmate.pharmacy.domain.riders;

import in.medmate.pharmacy.shared.security.SecretText;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import java.util.UUID;

/**
 * New bank details of somebody who gets money from MedMate, on hold until somebody has called the
 * number that was on file before.
 */
@MappedSuperclass
public abstract class BankChange {

  public static final String WAITING = "waiting";
  public static final String CONFIRMED = "confirmed";
  public static final String REFUSED = "refused";

  /** The details were changed again before anybody decided. */
  public static final String REPLACED = "replaced";

  @Id private UUID id;

  @Column(nullable = false, length = 10)
  private String state;

  @Column(name = "new_kind", nullable = false, length = 10)
  private String newKind;

  @Column(name = "new_holder", columnDefinition = "text")
  private String newHolder;

  @Column(name = "new_account_number", columnDefinition = "text")
  @Convert(converter = SecretText.class)
  private String newAccountNumber;

  @Column(name = "new_ifsc", columnDefinition = "text")
  private String newIfsc;

  @Column(name = "new_upi_id", columnDefinition = "text")
  @Convert(converter = SecretText.class)
  private String newUpiId;

  @Column(name = "old_kind", length = 10)
  private String oldKind;

  @Column(name = "old_holder", columnDefinition = "text")
  private String oldHolder;

  @Column(name = "old_account_number", columnDefinition = "text")
  @Convert(converter = SecretText.class)
  private String oldAccountNumber;

  @Column(name = "old_ifsc", columnDefinition = "text")
  private String oldIfsc;

  @Column(name = "old_upi_id", columnDefinition = "text")
  @Convert(converter = SecretText.class)
  private String oldUpiId;

  @Column(nullable = false, length = 20)
  private String phone;

  @Column(name = "changed_at", nullable = false)
  private Instant changedAt;

  @Column(name = "decided_by")
  private UUID decidedBy;

  @Column(name = "decided_at")
  private Instant decidedAt;

  protected BankChange() {}

  /**
   * @param old the confirmed details, or null when these are the first ones
   * @param phone on file before the change
   */
  protected BankChange(RiderBank fresh, RiderBank old, String phone, Instant now) {
    this.id = UUID.randomUUID();
    this.state = WAITING;
    this.newKind = fresh.kind();
    this.newHolder = fresh.holder();
    this.newAccountNumber = fresh.accountNumber();
    this.newIfsc = fresh.ifsc();
    this.newUpiId = fresh.upiId();
    if (old != null) {
      this.oldKind = old.kind();
      this.oldHolder = old.holder();
      this.oldAccountNumber = old.accountNumber();
      this.oldIfsc = old.ifsc();
      this.oldUpiId = old.upiId();
    }
    this.phone = phone;
    this.changedAt = now;
  }

  /**
   * @param by null when other details replaced these
   */
  public void close(String state, UUID by, Instant now) {
    this.state = state;
    this.decidedBy = by;
    this.decidedAt = now;
  }

  public RiderBank fresh() {
    return RiderBank.of(newKind, newHolder, newAccountNumber, newIfsc, newUpiId);
  }

  /** Null when there were none. */
  public RiderBank old() {
    return RiderBank.of(oldKind, oldHolder, oldAccountNumber, oldIfsc, oldUpiId);
  }

  public UUID getId() {
    return id;
  }

  public String getState() {
    return state;
  }

  public String getPhone() {
    return phone;
  }

  public Instant getChangedAt() {
    return changedAt;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }
}
