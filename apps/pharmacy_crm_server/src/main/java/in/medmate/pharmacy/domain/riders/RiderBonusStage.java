package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rider_daily_bonus_stage")
public class RiderBonusStage {

  @Id
  @Column(name = "order_count")
  private Integer orderCount;

  @Column(name = "bonus_rupees", nullable = false)
  private int bonusRupees;

  protected RiderBonusStage() {}

  public static RiderBonusStage create(int orderCount, int bonusRupees) {
    RiderBonusStage row = new RiderBonusStage();
    row.orderCount = orderCount;
    row.bonusRupees = bonusRupees;
    return row;
  }

  public int getOrderCount() {
    return orderCount;
  }

  public int getBonusRupees() {
    return bonusRupees;
  }
}
