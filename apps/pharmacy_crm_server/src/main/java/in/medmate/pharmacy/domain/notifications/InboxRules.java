package in.medmate.pharmacy.domain.notifications;

import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.support.SupportRules;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;

public final class InboxRules {

  public static final String ORDER_NEW = "order_new";
  public static final String RIDER_ARRIVED = "rider_arrived";
  public static final String STILL_LOOKING = "still_looking";
  public static final String SUPPORT_REPLY = "support_reply";
  public static final String SUPPORT_RESOLVED = "support_resolved";
  public static final String STOCK_LOW = "stock_low";
  public static final String STOCK_OUT = "stock_out";
  public static final String STOCK_EXPIRING = "stock_expiring";
  public static final String STOCK_EXPIRED = "stock_expired";
  public static final String PAYOUT_BANK = "payout_bank";

  public static final String PAYOUTS_HREF = "/reports/payouts";

  public static final String MISSING = "Notification was not found";
  public static final String CANNOT_READ = "Notifications are not available";

  InboxRules() {}

  public static boolean member(Principal principal) {
    if (principal == null || principal.disabled() || principal.pharmacyId() == null) {
      return false;
    }
    if (!"approved".equals(principal.verificationStatus())) {
      return false;
    }
    return principal.kind() == AccountKind.PHARMACY_OWNER
        || principal.kind() == AccountKind.PHARMACY_STAFF;
  }

  public static boolean visible(Principal principal, String type) {
    if (!member(principal) || type == null) {
      return false;
    }
    UUID pharmacyId = principal.pharmacyId();
    return switch (type) {
      case ORDER_NEW, RIDER_ARRIVED, STILL_LOOKING ->
          AccessPolicy.pharmacy(principal, pharmacyId, "online-orders:read");
      case SUPPORT_REPLY, SUPPORT_RESOLVED -> SupportRules.approvedOwner(principal);
      case STOCK_LOW, STOCK_OUT, STOCK_EXPIRING, STOCK_EXPIRED ->
          AccessPolicy.pharmacy(principal, pharmacyId, "inventory:read");
      case PAYOUT_BANK -> AccessPolicy.pharmacy(principal, pharmacyId, "reports:read");
      default -> false;
    };
  }

  public static String orderHref(UUID orderId) {
    return "/online-orders/" + orderId;
  }

  public static String supportHref(UUID caseId) {
    return "/support/" + caseId;
  }

  public static String stockHref(String filter) {
    return "/inventory?filter=" + filter;
  }

  public static String stockBody(int count, String singular, String plural) {
    return count + " " + (count == 1 ? singular : plural);
  }
}
