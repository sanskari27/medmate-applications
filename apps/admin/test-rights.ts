import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Right, Session } from "@/libs/types";

/** What the server sends for each role. StaffRightTest on the server guards the same list. */
const RIGHTS: Record<string, Right[]> = {
  finance: [
    "orders:read",
    "pharmacies:read",
    "pharmacy-tax:read",
    "pharmacy-trading:read",
    "rider-bank:read",
    "rider-rates:read",
    "rider-bank:act",
    "rider-rates:prepare",
    "payouts:read",
    "payouts:act",
    "coupons:read",
    "approvals:prepare",
  ],
  support: [
    "orders:read",
    "orders:act",
    "pharmacies:read",
    "catalog:read",
    "support:read",
    "support:act",
    "leads:act",
    "coupons:read",
    "messages:read",
    "approvals:prepare",
  ],
  sales: [
    "pharmacies:read",
    "catalog:read",
    "catalog:act",
    "leads:act",
    "coupons:read",
    "coupons:act",
    "approvals:prepare",
  ],
  compliance: [
    "orders:read",
    "applications:act",
    "pharmacies:read",
    "pharmacy-tax:read",
    "pharmacy-trading:read",
    "pharmacy-lock:prepare",
    "riders:act",
    "rider-bank:read",
    "rider-rates:read",
    "payouts:read",
    "catalog:read",
    "support:read",
    "staff:read",
    "audit:read",
    "messages:read",
    "approvals:prepare",
  ],
  pharmacist: ["orders:read", "pharmacies:read", "prescriptions:act", "catalog:read"],
  admin: [
    "orders:read",
    "orders:act",
    "applications:act",
    "applications-final:act",
    "pharmacies:read",
    "pharmacy-tax:read",
    "pharmacy-trading:read",
    "pharmacy-lock:act",
    "riders:act",
    "rider-bank:read",
    "rider-rates:read",
    "rider-bank:act",
    "rider-rates:prepare",
    "prescriptions:act",
    "payouts:read",
    "payouts:act",
    "catalog:read",
    "catalog:act",
    "support:read",
    "support:act",
    "leads:act",
    "coupons:read",
    "coupons:act",
    "staff:read",
    "staff:act",
    "audit:read",
    "messages:read",
    "approvals:prepare",
    "approvals:act",
  ],
};

export function rightsOf(...roles: string[]): Right[] {
  return [...new Set(roles.flatMap((role) => RIGHTS[role] ?? []))];
}

/** Stores a session, so that the next store starts with this person signed in. */
export function signInAs(...roles: string[]) {
  const admin = roles.includes("admin");
  const session: Session = {
    accessToken: "access",
    refreshToken: "refresh",
    expiresIn: 900,
    account: {
      id: "account-id",
      accountType: admin ? "admin" : "staff",
      phone: "+919876543210",
      displayName: "Ada",
      pharmacyId: null,
      pharmacyRole: null,
      verificationStatus: null,
      rejection: null,
      subtypes: admin ? [] : roles,
      permissions: [],
      rights: rightsOf(...roles),
      pinSetupRequired: false,
    },
  };
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
}
