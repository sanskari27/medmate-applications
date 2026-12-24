import type { PrescriptionStatus } from "@/libs/types/prescriptions";
import type { Tone } from "@/libs/types/tone";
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

export function formatWhen(value: string): string {
  const formatted = displayDateTime(value);
  return formatted === "—" ? value : formatted;
}
