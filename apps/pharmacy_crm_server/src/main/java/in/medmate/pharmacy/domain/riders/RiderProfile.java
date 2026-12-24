package in.medmate.pharmacy.domain.riders;

import in.medmate.pharmacy.domain.riders.RiderOnboarding.Draft;
import in.medmate.pharmacy.shared.security.SecretText;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "rider_profile")
// A rider who goes online must not write back bank details that were refused at the same moment.
@DynamicUpdate
public class RiderProfile {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(name = "partner_type")
  private String partnerType;

  private String name;

  @Column(name = "whatsapp_number")
  private String whatsappNumber;

  private String email;

  @Column(name = "aadhaar_number")
  @Convert(converter = SecretText.class)
  private String aadhaarNumber;

  @Column(name = "pan_number")
  @Convert(converter = SecretText.class)
  private String panNumber;

  @Column(name = "driving_licence_number")
  private String drivingLicenceNumber;

  @Column(name = "registration_certificate_number")
  private String registrationCertificateNumber;

  @Column(name = "date_of_birth")
  private LocalDate dateOfBirth;

  @Column(name = "emergency_phone")
  private String emergencyPhone;

  @Column(name = "referral_code")
  private String referralCode;

  @Column(name = "police_consent", nullable = false)
  private boolean policeConsent;

  @Column(name = "payout_kind")
  private String payoutKind;

  @Column(name = "account_holder")
  private String accountHolder;

  @Column(name = "account_number")
  @Convert(converter = SecretText.class)
  private String accountNumber;

  private String ifsc;

  @Column(name = "upi_id")
  private String upiId;

  @Column(name = "payout_accepted", nullable = false)
  private boolean payoutAccepted;

  @Column(name = "verification_status", nullable = false)
  private String verificationStatus;

  @Column(nullable = false)
  private boolean online;

  @Column(name = "submitted_at")
  private Instant submittedAt;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  @Column(name = "review_comment")
  private String reviewComment;

  @Column(name = "reviewer_id")
  private UUID reviewerId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected RiderProfile() {}

  public static RiderProfile open(UUID accountId, Instant now) {
    RiderProfile row = new RiderProfile();
    row.accountId = accountId;
    row.verificationStatus = "incomplete";
    row.createdAt = now;
    row.updatedAt = now;
    return row;
  }

  public void apply(Draft draft, Instant now) {
    this.partnerType = draft.partnerType();
    this.name = draft.name();
    this.whatsappNumber = draft.whatsapp();
    this.email = draft.email();
    this.aadhaarNumber = draft.aadhaar();
    this.panNumber = draft.pan();
    this.drivingLicenceNumber = draft.licence();
    this.registrationCertificateNumber = draft.registration();
    this.dateOfBirth = draft.dateOfBirth();
    this.emergencyPhone = draft.emergency();
    this.referralCode = draft.referral();
    this.policeConsent = draft.policeConsent();
    this.payoutKind = draft.payoutKind();
    this.accountHolder = draft.holder();
    this.accountNumber = draft.accountNumber();
    this.ifsc = draft.ifsc();
    this.upiId = draft.upi();
    this.payoutAccepted = draft.payoutAccepted();
    this.verificationStatus = draft.status();
    this.updatedAt = now;
    if (draft.submitted()) {
      this.submittedAt = now;
      this.reviewComment = null;
      this.reviewedAt = null;
      this.reviewerId = null;
    }
  }

  /** Null while the rider has not chosen a way to be paid. */
  public RiderBank bank() {
    return RiderBank.of(payoutKind, accountHolder, accountNumber, ifsc, upiId);
  }

  /** Staff refused the new details, so the old ones stand here again. Null when there were none. */
  public void restore(RiderBank old, Instant now) {
    this.payoutKind = old == null ? null : old.kind();
    this.accountHolder = old == null ? null : old.holder();
    this.accountNumber = old == null ? null : old.accountNumber();
    this.ifsc = old == null ? null : old.ifsc();
    this.upiId = old == null ? null : old.upiId();
    this.payoutAccepted = old != null;
    this.updatedAt = now;
  }

  public void setOnline(boolean online) {
    this.online = online;
  }

  public void review(String status, String comment, UUID reviewerId, Instant now, boolean offline) {
    this.verificationStatus = status;
    this.reviewComment = comment;
    this.reviewerId = reviewerId;
    this.reviewedAt = now;
    this.updatedAt = now;
    if (offline) {
      this.online = false;
    }
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getPartnerType() {
    return partnerType;
  }

  public String getName() {
    return name;
  }

  public String getWhatsappNumber() {
    return whatsappNumber;
  }

  public String getEmail() {
    return email;
  }

  public String getAadhaarNumber() {
    return aadhaarNumber;
  }

  public String getPanNumber() {
    return panNumber;
  }

  public String getDrivingLicenceNumber() {
    return drivingLicenceNumber;
  }

  public String getRegistrationCertificateNumber() {
    return registrationCertificateNumber;
  }

  public LocalDate getDateOfBirth() {
    return dateOfBirth;
  }

  public String getEmergencyPhone() {
    return emergencyPhone;
  }

  public String getReferralCode() {
    return referralCode;
  }

  public boolean isPoliceConsent() {
    return policeConsent;
  }

  public String getPayoutKind() {
    return payoutKind;
  }

  public String getAccountHolder() {
    return accountHolder;
  }

  public String getAccountNumber() {
    return accountNumber;
  }

  public String getIfsc() {
    return ifsc;
  }

  public String getUpiId() {
    return upiId;
  }

  public boolean isPayoutAccepted() {
    return payoutAccepted;
  }

  public String getVerificationStatus() {
    return verificationStatus;
  }

  public boolean isOnline() {
    return online;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public Instant getReviewedAt() {
    return reviewedAt;
  }

  public String getReviewComment() {
    return reviewComment;
  }

  public UUID getReviewerId() {
    return reviewerId;
  }

  public RiderOnboarding.State state(
      int photos,
      boolean aadhaar,
      boolean pan,
      boolean licence,
      boolean registration,
      boolean insurance) {
    return new RiderOnboarding.State(
        verificationStatus,
        partnerType,
        name,
        whatsappNumber,
        email,
        aadhaarNumber,
        panNumber,
        drivingLicenceNumber,
        registrationCertificateNumber,
        dateOfBirth,
        emergencyPhone,
        referralCode,
        policeConsent,
        payoutKind,
        accountHolder,
        accountNumber,
        ifsc,
        upiId,
        payoutAccepted,
        aadhaar,
        pan,
        licence,
        registration,
        insurance,
        photos);
  }
}
