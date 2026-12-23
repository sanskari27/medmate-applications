package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_offers")
public class OrderOffer {

  @Id
  @Column(name = "order_id")
  private UUID orderId;

  @Column(nullable = false, columnDefinition = "text")
  private String wave;

  @Column(name = "radius_km", nullable = false, precision = 8, scale = 2)
  private BigDecimal radiusKm;

  @Column(name = "next_wave_at", nullable = false)
  private Instant nextWaveAt;

  @Column(name = "closed_at")
  private Instant closedAt;

  protected OrderOffer() {}

  public static OrderOffer open(
      UUID orderId, String wave, BigDecimal radiusKm, Instant nextWaveAt) {
    OrderOffer row = new OrderOffer();
    row.orderId = orderId;
    row.wave = wave;
    row.radiusKm = radiusKm;
    row.nextWaveAt = nextWaveAt;
    return row;
  }

  public void advance(String wave, BigDecimal radiusKm, Instant nextWaveAt) {
    this.wave = wave;
    this.radiusKm = radiusKm;
    this.nextWaveAt = nextWaveAt;
  }

  public void reopen(String wave, BigDecimal radiusKm, Instant nextWaveAt) {
    advance(wave, radiusKm, nextWaveAt);
    this.closedAt = null;
  }

  public void close(Instant closedAt) {
    this.closedAt = closedAt;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public String getWave() {
    return wave;
  }

  public BigDecimal getRadiusKm() {
    return radiusKm;
  }

  public Instant getNextWaveAt() {
    return nextWaveAt;
  }

  public Instant getClosedAt() {
    return closedAt;
  }
}
