package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.approvals.Approvals.Ask;
import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.approvals.Reasons;
import in.medmate.pharmacy.application.orders.OrderHttp;
import in.medmate.pharmacy.domain.approvals.ApprovalRequest.Target;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** PAY-8: an amount, plus or minus, that finance adds to an order. Always with a second person. */
@Service
public class PayoutCorrections {

  private final PaymentLedger ledger;
  private final PharmacyPayoutRepository payouts;
  private final CorrectionRules rules;
  private final Approvals approvals;

  public PayoutCorrections(
      PaymentLedger ledger,
      PharmacyPayoutRepository payouts,
      CorrectionRules rules,
      Approvals approvals) {
    this.ledger = ledger;
    this.payouts = payouts;
    this.rules = rules;
    this.approvals = approvals;
  }

  /**
   * @param correctsId an earlier correction of this order that was wrong, or null
   */
  @Transactional
  public Receipt ask(
      UUID pharmacyId, UUID payoutId, UUID correctsId, String amountRaw, String code, String note) {
    Principal actor = PayoutAccess.staff(StaffRight.PAYOUTS_ACT);
    BigDecimal amount = OrderHttp.get(() -> PayoutRules.amount(amountRaw));
    Reason reason = Reasons.require(ReasonCodes.MONEY_CORRECTION, code, note);
    ledger.lock(pharmacyId);
    PharmacyPayout payout =
        payouts
            .findByIdAndPharmacyId(payoutId, pharmacyId)
            .orElseThrow(() -> ApiException.notFound("Order was not found"));
    rules.check(payout, correctsId, amount);
    return approvals.ask(
        new Ask(
            CorrectionApproval.TYPE,
            new Target("payout", payoutId.toString()),
            null,
            new CorrectionApproval.Values(
                pharmacyId,
                payoutId,
                correctsId,
                OrderRules.text(amount),
                reason.code(),
                reason.note(),
                actor.accountId()),
            PayoutAccess.words(reason)));
  }
}
