package in.medmate.pharmacy.domain.crm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "loyalty_redemption")
public class LoyaltyRedemption {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(nullable = false)
  private int points;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal amount;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected LoyaltyRedemption() {}

  public static LoyaltyRedemption create(
      UUID pharmacyId, String phone, int points, Instant recordedAt) {
    LoyaltyRedemption row = new LoyaltyRedemption();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.phone = phone;
    row.points = points;
    row.amount = BigDecimal.valueOf(points).setScale(2);
    row.recordedAt = recordedAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getPhone() {
    return phone;
  }

  public int getPoints() {
    return points;
  }

  public Instant getRecordedAt() {
    return recordedAt;
  }
}
