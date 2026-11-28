import type { RequestStatus } from "./types";

const LABELS: Record<RequestStatus, string> = {
  pending: "Pending",
  completed: "Completed",
  rejected: "Rejected",
  cancelled: "Cancelled",
};

export function statusLabel(status: string): string {
  if (
    status === "pending" ||
    status === "completed" ||
    status === "rejected" ||
    status === "cancelled"
  ) {
    return LABELS[status];
  }
  return status;
}

export function formatWhen(value: string | null): string {
  if (value === null) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}
