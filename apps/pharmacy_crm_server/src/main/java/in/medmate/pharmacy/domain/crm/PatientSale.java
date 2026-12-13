package in.medmate.pharmacy.domain.crm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_sale")
public class PatientSale {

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

  @Column(nullable = false, columnDefinition = "text")
  private String tender;

  @Column(nullable = false)
  private int units;

  @Column(nullable = false)
  private boolean prescribed;

  protected PatientSale() {}

  public static PatientSale create(
      UUID pharmacyId,
      String phone,
      String number,
      Instant soldAt,
      BigDecimal payable,
      String tender,
      int units,
      boolean prescribed) {
    PatientSale row = new PatientSale();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.phone = phone;
    row.number = number;
    row.soldAt = soldAt;
    row.payable = payable;
    row.tender = tender;
    row.units = units;
    row.prescribed = prescribed;
    return row;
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

  public String getTender() {
    return tender;
  }

  public int getUnits() {
    return units;
  }
}
