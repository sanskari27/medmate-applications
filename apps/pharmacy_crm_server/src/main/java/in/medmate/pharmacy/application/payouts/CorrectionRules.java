package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.orders.PayoutCorrection;
import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import in.medmate.pharmacy.persistence.orders.PayoutCorrectionRepository;
import in.medmate.pharmacy.persistence.orders.PayoutEntryRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** What a correction may be. Read it only while the shop is locked. */
@Component
class CorrectionRules {

  private final PayoutCorrectionRepository corrections;
  private final PayoutEntryRepository entries;

  CorrectionRules(PayoutCorrectionRepository corrections, PayoutEntryRepository entries) {
    this.corrections = corrections;
    this.entries = entries;
  }

  void check(PharmacyPayout payout, UUID correctsId, BigDecimal amount) {
    if (amount.signum() == 0) {
      throw ApiException.badRequest("The correction cannot be 0.");
    }
    if (correctsId != null) {
      PayoutCorrection wrong =
          corrections
              .findById(correctsId)
              .filter(
                  row ->
                      row.getPayoutId().equals(payout.getId())
                          && PayoutCorrection.MANUAL.equals(row.getKind()))
              .orElseThrow(() -> ApiException.notFound("Correction was not found"));
      if (wrong.getAmount().signum() == amount.signum()
          || beyond(wrong.getAmount(), corrections.takenBack(correctsId), amount)) {
        throw ApiException.badRequest(
            "You can take back at most what is left of this correction of "
                + words(wrong.getAmount())
                + ".");
      }
    }
    if (beyond(payout.getNet(), corrections.manual(payout.getId()), amount)) {
      throw ApiException.badRequest(
          "All corrections of this order together cannot be more than its payout of "
              + ApprovalRules.rupees(payout.getNet())
              + ".");
    }
    if (amount.signum() < 0 && entries.worth(payout.getId()).add(amount).signum() < 0) {
      throw ApiException.badRequest("The order is not worth that much any more.");
    }
  }

  /** The shared rule of document 03, in the direction of the wanted amount. */
  private static boolean beyond(BigDecimal entry, BigDecimal corrected, BigDecimal wanted) {
    return !ApprovalRules.correctable(
        entry, wanted.signum() < 0 ? corrected.negate() : corrected, wanted.abs());
  }

  static String words(BigDecimal amount) {
    return (amount.signum() < 0 ? "−" : "+") + ApprovalRules.rupees(amount.abs());
  }
}
