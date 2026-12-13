package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "rider_duty")
public class RiderDuty {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(nullable = false)
  private boolean busy;

  protected RiderDuty() {}

  public static RiderDuty open(UUID accountId) {
    RiderDuty row = new RiderDuty();
    row.accountId = accountId;
    return row;
  }

  public void setBusy(boolean busy) {
    this.busy = busy;
  }

  public boolean isBusy() {
    return busy;
  }
}
