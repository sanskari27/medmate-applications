package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The entry of a person in the register of a state pharmacy council. */
@Entity
@Table(name = "pharmacist_registration")
public class PharmacistRegistration {

  public static final int WARN_DAYS = 30;

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(nullable = false, length = 40)
  private String number;

  @Column(nullable = false, length = 80)
  private String council;

  @Column(name = "valid_until", nullable = false)
  private LocalDate validUntil;

  @Column(name = "proof_key", nullable = false, length = 240)
  private String proofKey;

  @Column(name = "proof_type", nullable = false, length = 120)
  private String proofType;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  @Column(name = "recorded_by", nullable = false)
  private UUID recordedBy;

  protected PharmacistRegistration() {}

  public PharmacistRegistration(UUID accountId) {
    this.accountId = accountId;
  }

  public void record(String number, String council, LocalDate validUntil, UUID by, Instant now) {
    this.number = number;
    this.council = council;
    this.validUntil = validUntil;
    this.recordedBy = by;
    this.recordedAt = now;
  }

  public void prove(String key, String type) {
    this.proofKey = key;
    this.proofType = type;
  }

  /** The last day still counts. */
  public boolean valid(LocalDate today) {
    return !validUntil.isBefore(today);
  }

  /** {@code valid}, {@code ends_soon} or {@code ended}. */
  public String state(LocalDate today) {
    if (!valid(today)) {
      return "ended";
    }
    return validUntil.isAfter(today.plusDays(WARN_DAYS)) ? "valid" : "ends_soon";
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getNumber() {
    return number;
  }

  public String getCouncil() {
    return council;
  }

  public LocalDate getValidUntil() {
    return validUntil;
  }

  public String getProofKey() {
    return proofKey;
  }

  public String getProofType() {
    return proofType;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
