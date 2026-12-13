package in.medmate.pharmacy.domain.crm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_udhaar")
public class PatientUdhaar {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(nullable = false, columnDefinition = "text")
  private String number;

  @Column(name = "sold_at", nullable = false)
  private Instant soldAt;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal payable;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal returned;

  protected PatientUdhaar() {}

  public static PatientUdhaar open(
      UUID pharmacyId, String phone, String number, Instant soldAt, BigDecimal payable) {
    PatientUdhaar row = new PatientUdhaar();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.phone = phone;
    row.number = number;
    row.soldAt = soldAt;
    row.payable = payable;
    row.returned = new BigDecimal("0.00");
    return row;
  }

  public void addReturned(BigDecimal amount) {
    this.returned = returned.add(amount);
  }

  public String getPhone() {
    return phone;
  }

  public String getNumber() {
    return number;
  }

  public Instant getSoldAt() {
    return soldAt;
  }

  public BigDecimal getPayable() {
    return payable;
  }

  public BigDecimal getReturned() {
    return returned;
  }
}
