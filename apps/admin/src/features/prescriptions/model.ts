import type { PrescriptionStatus } from "./types";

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

export function formatWhen(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}
