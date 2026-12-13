package in.medmate.pharmacy.domain.leads;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "website_leads")
public class WebsiteLead {

  @Id private UUID id;

  @Column(nullable = false, columnDefinition = "text")
  private String site;

  @Column(name = "type", nullable = false, columnDefinition = "text")
  private String formType;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(columnDefinition = "text")
  private String phone;

  @Column(columnDefinition = "text")
  private String email;

  @Column(name = "pharmacy_name", columnDefinition = "text")
  private String pharmacyName;

  @Column(name = "city_pincode", columnDefinition = "text")
  private String cityPincode;

  @Column(columnDefinition = "text")
  private String area;

  @Column(columnDefinition = "text")
  private String city;

  @Column(name = "preferred_time", columnDefinition = "text")
  private String preferredTime;

  @Column(name = "monthly_sales", columnDefinition = "text")
  private String monthlySales;

  @Column(columnDefinition = "text")
  private String subject;

  @Column(columnDefinition = "text")
  private String message;

  @Column(columnDefinition = "text")
  private String source;

  @Column(columnDefinition = "text")
  private String notes;

  @Column(columnDefinition = "text")
  private String plan;

  private Boolean consent;

  @Column(name = "client_ip", nullable = false, columnDefinition = "text")
  private String clientIp;

  @Column(name = "marked_by")
  private UUID markedBy;

  @Column(name = "marked_at")
  private Instant markedAt;

  protected WebsiteLead() {}

  public static WebsiteLead create(LeadRules.Draft draft, String clientIp, Instant createdAt) {
    WebsiteLead lead = new WebsiteLead();
    lead.id = UUID.randomUUID();
    lead.site = draft.site();
    lead.formType = draft.type();
    lead.status = "new";
    lead.createdAt = createdAt;
    lead.name = draft.name();
    lead.phone = draft.phone();
    lead.email = draft.email();
    lead.pharmacyName = draft.pharmacyName();
    lead.cityPincode = draft.cityPincode();
    lead.area = draft.area();
    lead.city = draft.city();
    lead.preferredTime = draft.preferredTime();
    lead.monthlySales = draft.monthlySales();
    lead.subject = draft.subject();
    lead.message = draft.message();
    lead.source = draft.source();
    lead.notes = draft.notes();
    lead.plan = draft.plan();
    lead.consent = draft.consent();
    lead.clientIp = clientIp;
    return lead;
  }

  public void mark(String status, UUID accountId, Instant when) {
    this.status = status;
    this.markedBy = accountId;
    this.markedAt = when;
  }

  public UUID getId() {
    return id;
  }

  public String getSite() {
    return site;
  }

  public String getFormType() {
    return formType;
  }

  public String getStatus() {
    return status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public String getName() {
    return name;
  }

  public String getPhone() {
    return phone;
  }

  public String getEmail() {
    return email;
  }

  public String getPharmacyName() {
    return pharmacyName;
  }

  public String getCityPincode() {
    return cityPincode;
  }

  public String getArea() {
    return area;
  }

  public String getCity() {
    return city;
  }

  public String getPreferredTime() {
    return preferredTime;
  }

  public String getMonthlySales() {
    return monthlySales;
  }

  public String getSubject() {
    return subject;
  }

  public String getMessage() {
    return message;
  }

  public String getSource() {
    return source;
  }

  public String getNotes() {
    return notes;
  }

  public String getPlan() {
    return plan;
  }

  public Boolean getConsent() {
    return consent;
  }

  public String getClientIp() {
    return clientIp;
  }

  public UUID getMarkedBy() {
    return markedBy;
  }

  public Instant getMarkedAt() {
    return markedAt;
  }
}
