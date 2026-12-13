package in.medmate.pharmacy.domain.riders;

import in.medmate.pharmacy.domain.riders.RiderRules.Fix;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_location")
public class RiderLocation {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(nullable = false)
  private double latitude;

  @Column(nullable = false)
  private double longitude;

  private Double accuracy;

  private Double speed;

  private Double heading;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected RiderLocation() {}

  public static RiderLocation open(UUID accountId, Fix fix, Instant recordedAt) {
    RiderLocation row = new RiderLocation();
    row.accountId = accountId;
    row.record(fix, recordedAt);
    return row;
  }

  public void record(Fix fix, Instant recordedAt) {
    this.latitude = fix.latitude();
    this.longitude = fix.longitude();
    this.accuracy = fix.accuracy();
    this.speed = fix.speed();
    this.heading = fix.heading();
    this.recordedAt = recordedAt;
  }

  public double getLatitude() {
    return latitude;
  }

  public double getLongitude() {
    return longitude;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
