import { displayDateTime } from "@/libs/utils/dateUtils";
import { inr } from "@/libs/utils/moneyUtils";

export function canOpenOnlineOrders(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("online-orders:read");
}

export function canDecideOnlineOrders(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("online-orders:decide");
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
  return inr(value);
}

/** Visible order reference: the first six characters, shared with customer and rider. */
export function shortOrderId(id: string): string {
  const compact = id.replace(/-/g, "").slice(0, 6).toUpperCase();
  return compact.length > 0 ? `#${compact}` : "—";
}
