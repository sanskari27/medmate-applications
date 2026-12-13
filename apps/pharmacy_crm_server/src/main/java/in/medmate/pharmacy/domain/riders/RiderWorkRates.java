package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rider_work_rates")
public class RiderWorkRates {

  @Id private Short id;

  @Column(name = "per_order_rupees")
  private Integer perOrderRupees;

  @Column(name = "per_km_rupees")
  private Integer perKmRupees;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected RiderWorkRates() {}

  public static RiderWorkRates open(Instant updatedAt) {
    RiderWorkRates row = new RiderWorkRates();
    row.id = 1;
    row.updatedAt = updatedAt;
    return row;
  }

  public void replace(Integer perOrderRupees, Integer perKmRupees, Instant updatedAt) {
    this.perOrderRupees = perOrderRupees;
    this.perKmRupees = perKmRupees;
    this.updatedAt = updatedAt;
  }

  public Integer getPerOrderRupees() {
    return perOrderRupees;
  }

  public Integer getPerKmRupees() {
    return perKmRupees;
  }
}
