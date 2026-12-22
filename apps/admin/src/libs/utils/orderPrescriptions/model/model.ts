import type { OrderPrescriptionFilter } from "@/libs/types/orderPrescriptions";
import { displayDateTime } from "@/libs/utils/dateUtils";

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

export function statusTone(status: string): string {
  switch (status) {
    case "CONFIRMATION_PENDING":
    case "PRESCRIPTION_PENDING":
      return "bg-amber-bg text-gold-d";
    case "CANCELLED":
      return "bg-rose-bg text-rose";
    case "DELIVERED":
    case "ASSIGNING_RIDER":
    case "RIDER_ASSIGNED":
    case "RIDER_ARRIVED_PHARMACY":
    case "RIDER_ON_THE_WAY":
    case "RIDER_ARRIVED_CUSTOMER":
      return "bg-wash text-mid";
    default:
      return "bg-gray-pill text-muted";
  }
}

export function deliveryLabel(value: string): string {
  return value
    .toLowerCase()
    .split("_")
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(" ");
}

export function paymentLabel(value: string): string {
  return value
    .toLowerCase()
    .split("_")
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(" ");
}

export function formatWhen(value: string): string {
  const formatted = displayDateTime(value);
  return formatted === "—" ? value : formatted;
}

export function money(value: string | null | undefined): string {
  if (!value) return "—";
  return `₹${value}`;
}
