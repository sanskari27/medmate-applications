package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.orders.RiderDuty;
import in.medmate.pharmacy.persistence.orders.RiderDutyRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class OrderDuty implements RiderBusy {

  private final RiderDutyRepository duties;

  public OrderDuty(RiderDutyRepository duties) {
    this.duties = duties;
  }

  @Override
  public boolean busy(UUID accountId) {
    return duties.findById(accountId).map(RiderDuty::isBusy).orElse(false);
  }

  @Override
  public void setBusy(UUID accountId, boolean busy) {
    RiderDuty row = duties.findById(accountId).orElseGet(() -> RiderDuty.open(accountId));
    row.setBusy(busy);
    duties.save(row);
  }
}
