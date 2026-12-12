import type { RequestStatus } from "@/libs/types/medicineRequests";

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

export function statusTone(status: string): string {
  switch (status) {
    case "pending":
      return "bg-amber-bg text-gold-d";
    case "rejected":
    case "cancelled":
      return "bg-rose-bg text-rose";
    case "completed":
      return "bg-wash text-mid";
    default:
      return "bg-gray-pill text-muted";
  }
}

export function prescriptionNeedLabel(value: string): string {
  switch (value) {
    case "required":
      return "Rx required";
    case "not_required":
      return "No Rx";
    case "unsure":
      return "Rx unsure";
    default:
      return value;
  }
}

export function timingLabel(value: string): string {
  switch (value) {
    case "asap":
      return "ASAP";
    case "scheduled":
      return "Scheduled";
    default:
      return value;
  }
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
