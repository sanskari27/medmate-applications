import type { PrescriptionStatus } from "@/libs/types/prescriptions";
import { displayDateTime } from "@/libs/utils/dateUtils";

const LABELS: Record<PrescriptionStatus, string> = {
  pending: "Pending",
  approved: "Approved",
  rejected: "Rejected",
};

export function statusLabel(status: string): string {
  if (status === "pending" || status === "approved" || status === "rejected") {
    return LABELS[status];
  }
  return status;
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

export function formatWhen(value: string): string {
  const formatted = displayDateTime(value);
  return formatted === "—" ? value : formatted;
}
