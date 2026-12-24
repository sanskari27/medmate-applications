package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "pharmacy")
// A saved invoice setting must not write back an earlier decision of the review.
@DynamicUpdate
public class Pharmacy {

  @Id private UUID id;

  @Column(name = "owner_account_id", nullable = false, unique = true)
  private UUID ownerAccountId;

  @Column(name = "verification_status", nullable = false, length = 32)
  private String verificationStatus;

  /** The review of a change. The shop stays approved and keeps working meanwhile. */
  @Column(name = "recheck_status", length = 32)
  private String recheckStatus;

  @Column(name = "rejection_stage", length = 32)
  private String rejectionStage;

  @Column(name = "rejection_comment", length = 2000)
  private String rejectionComment;

  @Column(length = 160)
  private String name;

  @Column(length = 160)
  private String tagline;

  @Column(length = 160)
  private String email;

  @Column(length = 300)
  private String address;

  @Column(length = 80)
  private String city;

  @Column(length = 80)
  private String state;

  @Column(length = 6)
  private String pincode;

  @Column(name = "business_types", nullable = false, length = 2000)
  private String businessTypes = "[]";

  @Column(length = 80)
  private String industry;

  @Column(name = "registration_type", length = 40)
  private String registrationType;

  @Column(name = "pharmacy_type", length = 20)
  private String pharmacyType;

  @Column(length = 15)
  private String gstin;

  @Column(length = 10)
  private String pan;

  @Column(name = "drug_licence_no", length = 40)
  private String drugLicenceNo;

  @Column(name = "fssai_no", length = 40)
  private String fssaiNo;

  @Column(name = "trade_licence_no", length = 40)
  private String tradeLicenceNo;

  @Column(name = "enable_tds", nullable = false)
  private boolean enableTds;

  @Column(name = "enable_tcs", nullable = false)
  private boolean enableTcs;

  @Column(name = "pharmacist_name", length = 160)
  private String pharmacistName;

  @Column(name = "invoice_prefix", length = 16)
  private String invoicePrefix;

  @Column(length = 4000)
  private String terms;

  @Column(name = "accept_online_orders", nullable = false)
  private boolean acceptOnlineOrders;

  @Column(name = "self_order_kiosk", nullable = false)
  private boolean selfOrderKiosk;

  @Column(name = "e_invoicing", nullable = false)
  private boolean eInvoicing;

  @Column(name = "loose_selling", nullable = false)
  private boolean looseSelling;

  @Column(name = "low_stock_alerts", nullable = false)
  private boolean lowStockAlerts = true;

  @Column(name = "submitted_at")
  private Instant submittedAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "extra_details", nullable = false, length = 8000)
  private String extraDetails = "[]";

  @Column(name = "invoice_template", nullable = false, length = 16)
  private String invoiceTemplate = "classic";

  @Column(name = "invoice_accent", nullable = false, length = 7)
  private String invoiceAccent = "#1B3D29";

  @Column(name = "invoice_title", nullable = false, length = 80)
  private String invoiceTitle = "TAX INVOICE";

  @Column(name = "invoice_signatory", nullable = false, length = 80)
  private String invoiceSignatory = "Authorised signatory";

  @Column(name = "invoice_bank_line", nullable = false, length = 160)
  private String invoiceBankLine = "";

  @Column(name = "invoice_show_logo", nullable = false)
  private boolean invoiceShowLogo = true;

  @Column(name = "invoice_show_stamp", nullable = false)
  private boolean invoiceShowStamp;

  @Column(name = "invoice_show_bank", nullable = false)
  private boolean invoiceShowBank;

  private Double latitude;

  private Double longitude;

  protected Pharmacy() {}

  public Pharmacy(UUID id, UUID ownerAccountId, Instant createdAt) {
    this.id = id;
    this.ownerAccountId = ownerAccountId;
    this.verificationStatus = "incomplete";
    this.createdAt = createdAt;
  }

  public void applySubmission(OutletDraft draft, Instant submittedAt) {
    applyShared(draft);
    this.pharmacyType = draft.pharmacyType();
    this.invoicePrefix = draft.invoicePrefix();
    this.terms = draft.terms();
    this.acceptOnlineOrders = draft.acceptOnlineOrders();
    this.selfOrderKiosk = draft.selfOrderKiosk();
    this.looseSelling = draft.looseSelling();
    this.lowStockAlerts = true;
    this.verificationStatus = "pending_compliance";
    this.rejectionStage = null;
    this.rejectionComment = null;
    this.submittedAt = submittedAt;
  }

  public void applyProfile(OutletDraft draft, boolean reopen, Instant submittedAt) {
    applyShared(draft);
    this.eInvoicing = draft.eInvoicing();
    this.extraDetails = draft.extraDetails();
    if (reopen) {
      this.recheckStatus = "pending_compliance";
      this.submittedAt = submittedAt;
    }
  }

  public void applyInvoice(InvoiceDraft draft, boolean reopen, Instant submittedAt) {
    this.invoiceTemplate = draft.template();
    this.invoiceAccent = draft.accent();
    this.invoiceTitle = draft.title();
    this.invoicePrefix = draft.prefix();
    this.invoiceSignatory = draft.signatory();
    this.invoiceBankLine = draft.bankLine();
    this.invoiceShowBank = draft.showBank();
    this.invoiceShowLogo = draft.showLogo();
    this.invoiceShowStamp = draft.showStamp();
    this.terms = draft.terms();
    if (reopen) {
      this.recheckStatus = "pending_compliance";
      this.submittedAt = submittedAt;
    }
  }

  public void decide(String status, String stage, String comment) {
    if (recheckStatus != null && !"rejected".equals(status)) {
      this.recheckStatus = "approved".equals(status) ? null : status;
      return;
    }
    this.recheckStatus = null;
    this.verificationStatus = status;
    this.rejectionStage = stage;
    this.rejectionComment = comment;
  }

  private void applyShared(OutletDraft draft) {
    this.name = draft.name();
    this.tagline = draft.tagline();
    this.email = draft.email();
    this.address = draft.address();
    this.city = draft.city();
    this.state = draft.state();
    this.pincode = draft.pincode();
    this.latitude = draft.latitude();
    this.longitude = draft.longitude();
    this.businessTypes = draft.businessTypes();
    this.industry = draft.industry();
    this.registrationType = draft.registrationType();
    this.gstin = draft.gstin();
    this.pan = draft.pan();
    this.drugLicenceNo = draft.drugLicenceNo();
    this.fssaiNo = draft.fssaiNo();
    this.tradeLicenceNo = draft.tradeLicenceNo();
    this.enableTds = draft.enableTds();
    this.enableTcs = draft.enableTcs();
    this.pharmacistName = draft.pharmacistName();
    this.eInvoicing = draft.eInvoicing();
  }

  public UUID getId() {
    return id;
  }

  public UUID getOwnerAccountId() {
    return ownerAccountId;
  }

  public String getVerificationStatus() {
    return verificationStatus;
  }

  /** What a reviewer still has to decide, or the final status. */
  public String reviewStatus() {
    return recheckStatus == null ? verificationStatus : recheckStatus;
  }

  public String getRejectionStage() {
    return rejectionStage;
  }

  public String getRejectionComment() {
    return rejectionComment;
  }

  public String getName() {
    return name;
  }

  public String getTagline() {
    return tagline;
  }

  public String getEmail() {
    return email;
  }

  public String getAddress() {
    return address;
  }

  public String getCity() {
    return city;
  }

  public String getState() {
    return state;
  }

  public String getPincode() {
    return pincode;
  }

  public String getBusinessTypes() {
    return businessTypes;
  }

  public String getIndustry() {
    return industry;
  }

  public String getRegistrationType() {
    return registrationType;
  }

  public String getPharmacyType() {
    return pharmacyType;
  }

  public String getGstin() {
    return gstin;
  }

  public String getPan() {
    return pan;
  }

  public String getDrugLicenceNo() {
    return drugLicenceNo;
  }

  public String getFssaiNo() {
    return fssaiNo;
  }

  public String getTradeLicenceNo() {
    return tradeLicenceNo;
  }

  public boolean isEnableTds() {
    return enableTds;
  }

  public boolean isEnableTcs() {
    return enableTcs;
  }

  public String getPharmacistName() {
    return pharmacistName;
  }

  public String getInvoicePrefix() {
    return invoicePrefix;
  }

  public String getTerms() {
    return terms;
  }

  public void takeOnlineOrders(boolean open) {
    this.acceptOnlineOrders = open;
  }

  public boolean isAcceptOnlineOrders() {
    return acceptOnlineOrders;
  }

  public boolean isSelfOrderKiosk() {
    return selfOrderKiosk;
  }

  public boolean isEInvoicing() {
    return eInvoicing;
  }

  public boolean isLooseSelling() {
    return looseSelling;
  }

  public boolean isLowStockAlerts() {
    return lowStockAlerts;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public String getExtraDetails() {
    return extraDetails;
  }

  public String getInvoiceTemplate() {
    return invoiceTemplate;
  }

  public String getInvoiceAccent() {
    return invoiceAccent;
  }

  public String getInvoiceTitle() {
    return invoiceTitle;
  }

  public String getInvoiceSignatory() {
    return invoiceSignatory;
  }

  public String getInvoiceBankLine() {
    return invoiceBankLine;
  }

  public boolean isInvoiceShowLogo() {
    return invoiceShowLogo;
  }

  public boolean isInvoiceShowStamp() {
    return invoiceShowStamp;
  }

  public boolean isInvoiceShowBank() {
    return invoiceShowBank;
  }

  public Double getLatitude() {
    return latitude;
  }

  public Double getLongitude() {
    return longitude;
  }

  public record OutletDraft(
      String name,
      String tagline,
      String email,
      String address,
      String city,
      String state,
      String pincode,
      Double latitude,
      Double longitude,
      String businessTypes,
      String industry,
      String registrationType,
      String pharmacyType,
      String gstin,
      String pan,
      String drugLicenceNo,
      String fssaiNo,
      String tradeLicenceNo,
      boolean enableTds,
      boolean enableTcs,
      String pharmacistName,
      String invoicePrefix,
      String terms,
      boolean acceptOnlineOrders,
      boolean selfOrderKiosk,
      boolean eInvoicing,
      boolean looseSelling,
      String extraDetails) {}

  public record InvoiceDraft(
      String template,
      String accent,
      String title,
      String prefix,
      String signatory,
      String bankLine,
      boolean showBank,
      String terms,
      boolean showLogo,
      boolean showStamp) {}
}
