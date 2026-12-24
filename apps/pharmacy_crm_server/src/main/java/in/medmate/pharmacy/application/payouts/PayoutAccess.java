package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.orders.OrderHttp;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;

/** Who asks, and how a wrong entry becomes an answer. */
final class PayoutAccess {

  /** The type of the receiver in the total of 24 hours. */
  static final String RECEIVER = "pharmacy";

  private PayoutAccess() {}

  static Principal staff(StaffRight right) {
    Principal actor = CurrentPrincipal.require();
    if (!right.allows(actor)) {
      throw ApiException.forbidden("Payouts are not allowed");
    }
    return actor;
  }

  static String reason(String raw) {
    return OrderHttp.get(() -> PayoutRules.reason(raw));
  }

  /** The reason in words, for the person who decides about a request. */
  static String words(Reason reason) {
    String label = ReasonCodes.label("payout", reason.code());
    return reason.note() == null ? label : label + ". " + reason.note();
  }
}
