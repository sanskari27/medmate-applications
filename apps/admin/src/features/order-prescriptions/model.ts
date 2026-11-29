import type { OrderPrescriptionFilter } from "./types";

const FILTER_LABELS: Record<OrderPrescriptionFilter, string> = {
  pending: "Pending",
  forwarded: "Forwarded",
  rejected: "Rejected",
  all: "All",
};

export function filterLabel(filter: OrderPrescriptionFilter): string {
  return FILTER_LABELS[filter];
}

export function statusLabel(status: string): string {
  return status
    .toLowerCase()
    .split("_")
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(" ");
}

export function formatWhen(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}

export function money(value: string | null | undefined): string {
  if (!value) return "—";
  return `₹${value}`;
}
