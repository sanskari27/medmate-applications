package in.medmate.pharmacy.domain.privacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** One look at sensitive data by somebody else, or a try that was refused. Never changed. */
@Entity
@Table(name = "health_access_log")
public class HealthAccess {

  public static final String PRESCRIPTION = "prescription";
  public static final String PATIENT = "patient";
  public static final String MEDICINE_REQUEST = "medicine_request";
  public static final String RIDER_DOCUMENT = "rider_document";
  public static final String PHARMACY_DOCUMENT = "pharmacy_document";
  public static final String STAFF_DOCUMENT = "staff_document";
  public static final String SUPPORT_PHOTO = "support_photo";
  // The documents name these two views as actions.
  public static final String RIDER_NUMBER = "rider.number_view";
  public static final String PHARMACY_NUMBER = "pharmacy.number_view";
  public static final String STAFF_NUMBER = "staff.number_view";

  /** The database allows the same kinds. No staff route opens the last two yet. */
  public static final Set<String> KINDS =
      Set.of(
          PRESCRIPTION,
          PATIENT,
          MEDICINE_REQUEST,
          RIDER_DOCUMENT,
          PHARMACY_DOCUMENT,
          STAFF_DOCUMENT,
          SUPPORT_PHOTO,
          RIDER_NUMBER,
          PHARMACY_NUMBER,
          STAFF_NUMBER,
          "health_profile",
          "export");

  /** The numbers that staff can open one by one. */
  private static final Set<String> NUMBERS =
      Set.of(
          "phone",
          "gstin",
          "pan",
          "drugLicenceNo",
          "fssaiNo",
          "tradeLicenceNo",
          "accountNumber",
          "upiId",
          "newAccountNumber",
          "newUpiId",
          "aadhaarNumber",
          "panNumber",
          "drivingLicenceNumber",
          "registrationCertificateNumber");

  @Id private UUID id;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "subject_account_id")
  private UUID subjectAccountId;

  @Column(name = "pharmacy_id")
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String kind;

  @Column(name = "record_id", nullable = false, columnDefinition = "text")
  private String recordId;

  @Column(name = "viewed_at", nullable = false)
  private Instant viewedAt;

  @Column(columnDefinition = "text")
  private String detail;

  @Column(columnDefinition = "text")
  private String reason;

  @Column(nullable = false)
  private boolean refused;

  @Column(name = "request_id", columnDefinition = "text")
  private String requestId;

  @Column(name = "network_address", columnDefinition = "text")
  private String networkAddress;

  protected HealthAccess() {}

  public static HealthAccess of(
      UUID actorAccountId,
      UUID subjectAccountId,
      UUID pharmacyId,
      String kind,
      String recordId,
      Instant viewedAt) {
    HealthAccess row = new HealthAccess();
    row.id = UUID.randomUUID();
    row.actorAccountId = actorAccountId;
    row.subjectAccountId = subjectAccountId;
    row.pharmacyId = pharmacyId;
    row.kind = kind;
    row.recordId = recordId;
    row.viewedAt = viewedAt;
    return row;
  }

  /**
   * Which number a person asked for. The client chose the text, so an unknown one is not stored.
   */
  public static String asked(String field) {
    return field != null && NUMBERS.contains(field) ? field : "unknown field";
  }

  /** The part of the record that was opened, such as a document slot, and why. */
  public HealthAccess because(String detail, String reason) {
    this.detail = detail;
    this.reason = reason;
    return this;
  }

  public HealthAccess refuse() {
    this.refused = true;
    return this;
  }

  public HealthAccess from(String requestId, String networkAddress) {
    this.requestId = requestId;
    this.networkAddress = networkAddress;
    return this;
  }

  public UUID getId() {
    return id;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public UUID getSubjectAccountId() {
    return subjectAccountId;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getKind() {
    return kind;
  }

  public String getRecordId() {
    return recordId;
  }

  public Instant getViewedAt() {
    return viewedAt;
  }

  public String getDetail() {
    return detail;
  }

  public String getReason() {
    return reason;
  }

  public boolean isRefused() {
    return refused;
  }
}
