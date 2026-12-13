package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_photo")
public class RiderPhoto {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "object_key", nullable = false)
  private String objectKey;

  @Column(name = "content_type", nullable = false)
  private String contentType;

  @Column(nullable = false)
  private double latitude;

  @Column(nullable = false)
  private double longitude;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected RiderPhoto() {}

  public static RiderPhoto create(
      UUID id,
      UUID accountId,
      String objectKey,
      String contentType,
      double latitude,
      double longitude,
      Instant createdAt) {
    RiderPhoto row = new RiderPhoto();
    row.id = id;
    row.accountId = accountId;
    row.objectKey = objectKey;
    row.contentType = contentType;
    row.latitude = latitude;
    row.longitude = longitude;
    row.createdAt = createdAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getObjectKey() {
    return objectKey;
  }

  public String getContentType() {
    return contentType;
  }

  public double getLatitude() {
    return latitude;
  }

  public double getLongitude() {
    return longitude;
  }
}
