package in.medmate.pharmacy.domain.hospital;

import in.medmate.pharmacy.domain.hospital.HospitalRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hospital")
public class Hospital {

  private static final BigDecimal ZERO = new BigDecimal("0.00");

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(name = "contact_name", nullable = false, columnDefinition = "text")
  private String contactName;

  @Column(name = "udhaar_given", nullable = false, precision = 14, scale = 2)
  private BigDecimal udhaarGiven;

  @Column(name = "udhaar_returned", nullable = false, precision = 14, scale = 2)
  private BigDecimal udhaarReturned;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal repaid;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(columnDefinition = "text")
  private String gstin;

  protected Hospital() {}

  public static Hospital open(UUID pharmacyId, Draft draft, Instant createdAt) {
    Hospital row = new Hospital();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.name = draft.name();
    row.phone = draft.phone();
    row.contactName = draft.contactName();
    row.gstin = draft.gstin();
    row.udhaarGiven = ZERO;
    row.udhaarReturned = ZERO;
    row.repaid = ZERO;
    row.createdAt = createdAt;
    return row;
  }

  public void rename(Draft draft) {
    this.name = draft.name();
    this.phone = draft.phone();
    this.contactName = draft.contactName();
    this.gstin = draft.gstin();
  }

  public void addGiven(BigDecimal amount) {
    this.udhaarGiven = udhaarGiven.add(amount);
  }

  public void addReturned(BigDecimal amount) {
    this.udhaarReturned = udhaarReturned.add(amount);
  }

  public void addRepaid(BigDecimal amount) {
    this.repaid = repaid.add(amount);
  }

  public BigDecimal outstanding() {
    return HospitalRules.outstanding(udhaarGiven, udhaarReturned, repaid);
  }

  public BigDecimal advance() {
    return HospitalRules.advance(udhaarGiven, udhaarReturned, repaid);
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getPhone() {
    return phone;
  }

  public String getContactName() {
    return contactName;
  }

  public String getGstin() {
    return gstin;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
