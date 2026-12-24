package in.medmate.pharmacy.application.riders.ports;

import java.math.BigDecimal;
import java.util.UUID;

/** MedMate's money at the rider. The wallet is the rider's own money and is not part of it. */
public interface RiderCash {

  /**
   * @param held cash that the rider has collected and not handed in
   * @param owed cash that is missing, and that the rider must pay back
   */
  record Sums(BigDecimal held, BigDecimal owed) {

    /** What counts for every limit. A shortage must not make room for more cash. */
    public BigDecimal total() {
      return held.add(owed);
    }
  }

  void collect(UUID accountId, UUID orderId, BigDecimal amount);

  Sums sums(UUID accountId);
}
