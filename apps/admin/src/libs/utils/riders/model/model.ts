export type RiderStatus = "incomplete" | "pending" | "approved" | "rejected";

export type RiderSummary = {
  accountId: string;
  phone: string;
  name: string | null;
  partnerType: string | null;
  verificationStatus: RiderStatus;
  submittedAt: string | null;
  completedOrders: number;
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
};

export type DailyBonusStage = {
  orderCount: number;
  bonusRupees: number;
};

export type RiderWorkRates = {
  perOrderRupees: number | null;
  perKmRupees: number | null;
  dailyBonuses: DailyBonusStage[];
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

export function slotLabel(slot: string): string {
  return SLOT_LABELS[slot] ?? slot;
}

export function statusLabel(status: string): string {
  return STATUS_LABELS[status as RiderStatus] ?? status;
}

export function statusTone(status: string): string {
  switch (status) {
    case "pending":
      return "bg-amber-bg text-gold-d";
    case "rejected":
      return "bg-rose-bg text-rose";
    case "approved":
      return "bg-wash text-mid";
    default:
      return "bg-gray-pill text-muted";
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
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

export function fieldValue(value: string | null | undefined): string {
  const trimmed = value?.trim();
  return trimmed && trimmed.length > 0 ? trimmed : "—";
}

export function canDecide(status: string): boolean {
  return status === "pending" || status === "rejected";
}
