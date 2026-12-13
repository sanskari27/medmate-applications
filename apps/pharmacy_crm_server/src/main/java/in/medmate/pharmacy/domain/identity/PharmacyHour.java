package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "pharmacy_hours")
public class PharmacyHour {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, length = 16)
  private String day;

  @Column(nullable = false)
  private boolean closed;

  @Column(name = "opens_at", length = 5)
  private String opensAt;

  @Column(name = "closes_at", length = 5)
  private String closesAt;

  protected PharmacyHour() {}

  public PharmacyHour(
      UUID id, UUID pharmacyId, String day, boolean closed, String opensAt, String closesAt) {
    this.id = id;
    this.pharmacyId = pharmacyId;
    this.day = day;
    this.closed = closed;
    this.opensAt = opensAt;
    this.closesAt = closesAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getDay() {
    return day;
  }

  public boolean isClosed() {
    return closed;
  }

  public String getOpensAt() {
    return opensAt;
  }

  public String getClosesAt() {
    return closesAt;
  }

  public void update(boolean closed, String opensAt, String closesAt) {
    this.closed = closed;
    this.opensAt = opensAt;
    this.closesAt = closesAt;
  }
}
