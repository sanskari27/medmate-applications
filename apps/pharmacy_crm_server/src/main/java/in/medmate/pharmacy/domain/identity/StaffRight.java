package in.medmate.pharmacy.domain.identity;

import static in.medmate.pharmacy.domain.identity.StaffRole.ADMIN;
import static in.medmate.pharmacy.domain.identity.StaffRole.COMPLIANCE;
import static in.medmate.pharmacy.domain.identity.StaffRole.FINANCE;
import static in.medmate.pharmacy.domain.identity.StaffRole.PHARMACIST;
import static in.medmate.pharmacy.domain.identity.StaffRole.SALES;
import static in.medmate.pharmacy.domain.identity.StaffRole.SUPPORT;

import in.medmate.pharmacy.shared.security.Principal;
import java.util.Arrays;
import java.util.List;

/**
 * The one map from MedMate role to right. Every staff route asks it, and the admin app gets its
 * menu and the role guide from it. The key ends in the kind of access: read, prepare (another
 * person approves) or act.
 */
public enum StaffRight {
  ORDERS_READ("orders:read", "Orders", FINANCE, SUPPORT, COMPLIANCE, PHARMACIST, ADMIN),
  ORDERS_ACT("orders:act", "Orders", SUPPORT, ADMIN),
  APPLICATIONS_ACT(
      "applications:act", "Pharmacy applications: read and first stage", COMPLIANCE, ADMIN),
  APPLICATIONS_FINAL_ACT("applications-final:act", "Pharmacy applications: final stage", ADMIN),
  PHARMACIES_READ(
      "pharmacies:read",
      "Pharmacy basic record",
      FINANCE,
      SUPPORT,
      SALES,
      COMPLIANCE,
      PHARMACIST,
      ADMIN),
  PHARMACY_TAX_READ(
      "pharmacy-tax:read", "Pharmacy tax numbers and documents", FINANCE, COMPLIANCE, ADMIN),
  PHARMACY_TRADING_READ(
      "pharmacy-trading:read", "Pharmacy trading totals", FINANCE, COMPLIANCE, ADMIN),
  PHARMACY_LOCK_PREPARE("pharmacy-lock:prepare", "Lock a pharmacy", COMPLIANCE),
  PHARMACY_LOCK_ACT("pharmacy-lock:act", "Lock a pharmacy", ADMIN),
  RIDERS_ACT("riders:act", "Riders: review", COMPLIANCE, ADMIN),
  RIDER_BANK_READ("rider-bank:read", "Riders: bank details", FINANCE, COMPLIANCE, ADMIN),
  RIDER_BANK_ACT("rider-bank:act", "Riders: bank details", FINANCE, ADMIN),
  RIDER_RATES_READ("rider-rates:read", "Rider rates", FINANCE, COMPLIANCE, ADMIN),
  RIDER_RATES_PREPARE("rider-rates:prepare", "Rider rates", FINANCE, ADMIN),
  // shortcut: every admin decides, a stored pharmacist registration comes with clinical review
  PRESCRIPTIONS_ACT("prescriptions:act", "Prescriptions and medicine requests", PHARMACIST, ADMIN),
  PAYOUTS_READ("payouts:read", "Payouts, rider cash and cash-outs", FINANCE, COMPLIANCE, ADMIN),
  /** Above the limit it only prepares, see {@code ApprovalRules}. */
  PAYOUTS_ACT("payouts:act", "Payouts, rider cash and cash-outs", FINANCE, ADMIN),
  CATALOG_READ("catalog:read", "Catalogue", SUPPORT, SALES, COMPLIANCE, PHARMACIST, ADMIN),
  CATALOG_ACT("catalog:act", "Catalogue", SALES, ADMIN),
  SUPPORT_READ("support:read", "Support cases and FAQs", SUPPORT, COMPLIANCE, ADMIN),
  SUPPORT_ACT("support:act", "Support cases and FAQs", SUPPORT, ADMIN),
  LEADS_ACT("leads:act", "Leads", SUPPORT, SALES, ADMIN),
  COUPONS_READ("coupons:read", "Coupons", FINANCE, SUPPORT, SALES, ADMIN),
  COUPONS_ACT("coupons:act", "Coupons", SALES, ADMIN),
  APPROVALS_PREPARE(
      "approvals:prepare",
      "Approvals: ask and see own requests",
      FINANCE,
      SUPPORT,
      SALES,
      COMPLIANCE,
      ADMIN),
  APPROVALS_ACT("approvals:act", "Approvals: decide", ADMIN),
  STAFF_READ("staff:read", "Staff", COMPLIANCE, ADMIN),
  STAFF_ACT("staff:act", "Staff", ADMIN),
  AUDIT_READ("audit:read", "Audit log and sensitive views", COMPLIANCE, ADMIN),
  MESSAGES_READ("messages:read", "Send log and channel health", SUPPORT, COMPLIANCE, ADMIN),
  TEAM_CHAT_USE(
      "team-chat:use", "Team Chat", FINANCE, SUPPORT, SALES, COMPLIANCE, PHARMACIST, ADMIN),
  SYSTEM_READ("system:read", "Metrics and API description", ADMIN);

  private final String key;
  private final String area;
  private final List<StaffRole> roles;

  StaffRight(String key, String area, StaffRole... roles) {
    this.key = key;
    this.area = area;
    this.roles = List.of(roles);
  }

  public String key() {
    return key;
  }

  public String area() {
    return area;
  }

  public List<StaffRole> roles() {
    return roles;
  }

  public boolean allows(Principal principal) {
    return principal != null
        && !principal.disabled()
        && roles.stream().anyMatch(role -> role.heldBy(principal));
  }

  public static List<String> keys(Principal principal) {
    return Arrays.stream(values())
        .filter(right -> right.allows(principal))
        .map(StaffRight::key)
        .toList();
  }
}
