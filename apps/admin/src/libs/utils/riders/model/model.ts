import type { Tone } from "@/libs/types/tone";
import { displayDateTime } from "@/libs/utils/dateUtils";

export type RiderStatus = "incomplete" | "pending" | "approved" | "rejected";

/** "bank_hold" is a filter: riders whose new bank details nobody has confirmed yet. */
export type RiderFilter = RiderStatus | "bank_hold";

export type RiderSummary = {
  accountId: string;
  phone: string;
  name: string | null;
  partnerType: string | null;
  verificationStatus: RiderStatus;
  submittedAt: string | null;
  completedOrders: number;
  /** Only in the list of bank changes: since when the rider waits for a call. */
  bankChangedAt: string | null;
};

export type RiderPhoto = {
  id: string;
  latitude: number;
  longitude: number;
  url: string;
};

export type RiderDetail = {
  accountId: string;
  phone: string;
  partnerType: string | null;
  name: string | null;
  whatsappNumber: string | null;
  email: string | null;
  aadhaarNumber: string | null;
  panNumber: string | null;
  drivingLicenceNumber: string | null;
  registrationCertificateNumber: string | null;
  dateOfBirth: string | null;
  emergencyPhone: string | null;
  referralCode: string | null;
  policeConsent: boolean;
  payoutKind: string | null;
  accountHolder: string | null;
  accountNumber: string | null;
  ifsc: string | null;
  upiId: string | null;
  payoutAccepted: boolean;
  documents: Record<string, string>;
  photos: RiderPhoto[];
  verificationStatus: RiderStatus;
  online: boolean;
  submittedAt: string | null;
  reviewedAt: string | null;
  reviewComment: string | null;
  /** New payout details that nobody has confirmed. The fields above are then still the old ones. */
  bankChange: BankChange | null;
};

export type BankChange = {
  id: string;
  changedAt: string;
  /** The number on file before the change. */
  phone: string;
  /** The rider had no details before. */
  first: boolean;
  /** The new number is another one, but it looks like the old one after masking. */
  sameLook: boolean;
  payoutKind: string;
  accountHolder: string | null;
  accountNumber: string | null;
  ifsc: string | null;
  upiId: string | null;
};

export type DailyBonusStage = {
  orderCount: number;
  bonusRupees: string;
};

export type RiderWorkRates = {
  perOrderRupees: string | null;
  perKmRupees: string | null;
  dailyBonuses: DailyBonusStage[];
};

export type StaffWorkRates = RiderWorkRates & {
  /** The request with new rates that waits for a second person. */
  approvalId: string | null;
  /** This person asked for it. */
  mine: boolean;
};

export type RiderPage = {
  riders: RiderSummary[];
  page: number;
  size: number;
  total: number;
};

const SLOT_LABELS: Record<string, string> = {
  aadhaar: "Aadhaar",
  pan: "PAN",
  driving_licence: "Driving licence",
  registration_certificate: "Registration certificate",
  insurance: "Insurance",
};

const STATUS_LABELS: Record<RiderStatus, string> = {
  incomplete: "Incomplete",
  pending: "Pending",
  approved: "Approved",
  rejected: "Rejected",
};

const PARTNER_LABELS: Record<string, string> = {
  DELIVERY_PARTNER: "Delivery partner",
  MEDMATE_EMPLOYEE: "Medmate employee",
};

export function riderName(name: string | null): string {
  return name?.trim() || "Rider";
}

export function slotLabel(slot: string): string {
  return SLOT_LABELS[slot] ?? slot;
}

export function statusLabel(status: string): string {
  return STATUS_LABELS[status as RiderStatus] ?? status;
}

export function statusTone(status: string): Tone {
  switch (status) {
    case "pending":
      return "warn";
    case "rejected":
      return "bad";
    case "approved":
      return "good";
    default:
      return "quiet";
  }
}

export function payoutLabel(kind: string | null | undefined): string {
  if (kind === "bank") return "Bank account";
  if (kind === "upi") return "UPI";
  return "—";
}

export function partnerLabel(type: string | null | undefined): string {
  if (!type) return "—";
  return PARTNER_LABELS[type] ?? type;
}

export function formatWhen(value: string | null | undefined): string {
  if (!value) return "—";
  const formatted = displayDateTime(value);
  return formatted === "—" ? value : formatted;
}

export function fieldValue(value: string | null | undefined): string {
  const trimmed = value?.trim();
  return trimmed && trimmed.length > 0 ? trimmed : "—";
}

export function canDecide(status: string): boolean {
  return status === "pending" || status === "rejected";
}
