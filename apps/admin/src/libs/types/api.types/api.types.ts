import type { AccountType, PharmacyPortalRole, VerificationStatus } from "../common.types";

export type ProblemDetail = {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  requestId?: string;
};

/** The rights that the admin app asks about. The server decides who holds them. */
export type Right =
  | "orders:read"
  | "orders:act"
  | "applications:act"
  | "applications-final:act"
  | "pharmacies:read"
  | "pharmacy-tax:read"
  | "pharmacy-trading:read"
  | "pharmacy-lock:prepare"
  | "pharmacy-lock:act"
  | "riders:act"
  | "rider-bank:read"
  | "rider-rates:read"
  | "rider-bank:act"
  | "rider-rates:prepare"
  | "prescriptions:act"
  | "payouts:read"
  | "payouts:act"
  | "catalog:read"
  | "catalog:act"
  | "support:read"
  | "support:act"
  | "leads:act"
  | "coupons:read"
  | "coupons:act"
  | "staff:read"
  | "staff:act"
  | "approvals:prepare"
  | "approvals:act"
  | "audit:read"
  | "messages:read"
  | "team-chat:use";

export type Account = {
  id: string;
  accountType: AccountType;
  phone: string;
  displayName: string | null;
  pharmacyId: string | null;
  pharmacyRole: PharmacyPortalRole | null;
  verificationStatus: VerificationStatus | null;
  rejection: { stage: string; comment: string } | null;
  subtypes: string[];
  permissions: string[];
  /** Missing in a session that was stored before the server sent rights. */
  rights?: Right[];
  /** Only for MedMate staff and admins. Missing in a session that was stored before. */
  emailConfirmed?: boolean;
  pinSetupRequired: boolean;
};

export type Session = {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
  account: Account;
};
