package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.PayoutCorrection;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PayoutCorrectionRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Books what a delivery or a return changes in the money that MedMate owes to a pharmacy. */
@Service
public class PayoutService {

  private final PharmacyPayoutRepository payouts;
  private final PayoutCorrectionRepository corrections;
  private final CustomerOrderPharmacyRepository shops;
  private final BigDecimal commissionPercent;
  private final AppClock clock;

  public PayoutService(
      PharmacyPayoutRepository payouts,
      PayoutCorrectionRepository corrections,
      CustomerOrderPharmacyRepository shops,
      @Value("${app.payouts.commission-percent:0}") BigDecimal commissionPercent,
      AppClock clock) {
    this.payouts = payouts;
    this.corrections = corrections;
    this.shops = shops;
    this.commissionPercent = commissionPercent;
    this.clock = clock;
  }

  /** Runs in the delivery transaction, so a delivered order always has its payout. */
  public void delivered(CustomerOrder order) {
    for (CustomerOrderPharmacy shop : shops.findByOrderIdOrderByPharmacyIdAsc(order.getId())) {
      payouts.save(
          PharmacyPayout.due(
              order.getId(),
              shop.getPharmacyId(),
              shop.getMerchandise().subtract(shop.getDiscount()).add(shop.getMedmateDiscount()),
              commissionPercent,
              clock.instant()));
    }
  }

  /**
   * The goods came back, so the shop is not owed them. It is an entry of its own, so it is accepted
   * at any time: the next payment contains it. The caller has locked the pharmacy.
   *
   * @param amount what the customer paid for the goods
   * @param fullPrice of the goods. MedMate gave the shop its part of the discount, so that comes
   *     back too
   */
  public void giveBack(UUID orderId, UUID pharmacyId, BigDecimal amount, BigDecimal fullPrice) {
    PharmacyPayout payout =
        payouts
            .findByOrderIdAndPharmacyId(orderId, pharmacyId)
            .orElseThrow(() -> ApiException.conflict(PayoutRules.NOT_DELIVERED));
    CustomerOrderPharmacy shop =
        shops.findByOrderIdAndPharmacyId(orderId, pharmacyId).orElseThrow();
    BigDecimal worth = amount;
    if (shop.getMedmateDiscount().signum() > 0) {
      worth =
          worth.add(
              fullPrice
                  .subtract(amount)
                  .multiply(shop.getMedmateDiscount())
                  .divide(shop.getDiscount(), 2, RoundingMode.HALF_UP));
    }
    BigDecimal before = payout.getReturned().add(corrections.returned(payout.getId()));
    worth = worth.min(payout.getGross().subtract(before));
    if (worth.signum() > 0) {
      corrections.save(PayoutCorrection.goods(payout, before, worth, clock.instant()));
    }
  }
}
