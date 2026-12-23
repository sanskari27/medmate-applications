package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_ride_offers")
public class RiderRideOffer {

  @Id private UUID id;

  @Column(name = "rider_id", nullable = false)
  private UUID riderId;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(name = "distance_km", nullable = false)
  private double distanceKm;

  @Column(name = "earn_rupees", nullable = false)
  private int earnRupees;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "denied_at")
  private Instant deniedAt;

  protected RiderRideOffer() {}

  public static RiderRideOffer open(
      UUID riderId, UUID orderId, double distanceKm, int earnRupees, Instant expiresAt) {
    RiderRideOffer row = new RiderRideOffer();
    row.id = UUID.randomUUID();
    row.riderId = riderId;
    row.orderId = orderId;
    row.status = "OFFERED";
    row.distanceKm = distanceKm;
    row.earnRupees = earnRupees;
    row.expiresAt = expiresAt;
    return row;
  }

  /** The offer ran out without an answer. A rider who said no is not asked again. */
  public boolean missed(Instant now) {
    return "EXPIRED".equals(status) || ("OFFERED".equals(status) && !expiresAt.isAfter(now));
  }

  public void offerAgain(double distanceKm, int earnRupees, Instant expiresAt) {
    this.status = "OFFERED";
    this.distanceKm = distanceKm;
    this.earnRupees = earnRupees;
    this.expiresAt = expiresAt;
  }

  public void approve() {
    this.status = "APPROVED";
  }

  public void deny(Instant deniedAt) {
    this.status = "DENIED";
    this.deniedAt = deniedAt;
  }

  public void expire() {
    this.status = "EXPIRED";
  }

  public UUID getRiderId() {
    return riderId;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public String getStatus() {
    return status;
  }

  public double getDistanceKm() {
    return distanceKm;
  }

  public int getEarnRupees() {
    return earnRupees;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public Instant getDeniedAt() {
    return deniedAt;
  }
}
