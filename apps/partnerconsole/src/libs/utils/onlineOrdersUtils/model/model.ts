import { displayDateTime } from "@/libs/utils/dateUtils";
import { inr } from "@/libs/utils/moneyUtils";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";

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
  switch (status) {
    case "PAYMENT_PENDING":
      return "Payment pending";
    case "PRESCRIPTION_PENDING":
      return "Prescription pending";
    case "CONFIRMATION_PENDING":
      return "New order";
    case "ASSIGNING_RIDER":
      return "Accepted";
    case "RIDER_ASSIGNED":
      return "Rider assigned";
    case "RIDER_ARRIVED_PHARMACY":
      return "Rider at pharmacy";
    case "CANCELLED":
      return "Cancelled";
    default:
      return status
        .toLowerCase()
        .split("_")
        .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
        .join(" ");
  }
}

export function statusTone(status: string): string {
  switch (status) {
    case "CONFIRMATION_PENDING":
    case "PRESCRIPTION_PENDING":
    case "PAYMENT_PENDING":
      return "bg-amber-bg text-gold-d";
    case "CANCELLED":
      return "bg-rose-bg text-rose";
    case "ASSIGNING_RIDER":
    case "RIDER_ASSIGNED":
    case "RIDER_ARRIVED_PHARMACY":
      return "bg-wash text-mid";
    default:
      return "bg-gray-pill text-muted";
  }
}

export function needsAction(status: string): boolean {
  return status === "CONFIRMATION_PENDING" || status === "PRESCRIPTION_PENDING";
}

export function showsRider(status: string): boolean {
  return status === "RIDER_ASSIGNED" || status === "RIDER_ARRIVED_PHARMACY";
}

export function unpaid(order: OnlineOrder): boolean {
  const pay = order.paymentStatus;
  if (pay === "PAID" || pay === "NOT_REQUIRED" || pay === "REFUNDED") return false;
  if (pay === "PENDING" || pay === "FAILED") return true;
  return order.paymentMethod === "COD" || order.paymentMethod === "CASH_ON_DELIVERY";
}

export function deliveryLabel(value: string): string {
  return value
    .toLowerCase()
    .split("_")
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(" ");
}

export function paymentLabel(value: string): string {
  if (value === "COD" || value === "CASH_ON_DELIVERY") return "Cash on Delivery";
  if (value === "UPI") return "UPI";
  if (value === "CARD") return "Card";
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

export function relativeWhen(value: string, now = Date.now()): string {
  const then = Date.parse(value);
  if (Number.isNaN(then)) return formatWhen(value);
  const minutes = Math.max(0, Math.round((now - then) / 60_000));
  if (minutes < 1) return "Just now";
  if (minutes < 60) return `${minutes} min ago`;
  const hours = Math.round(minutes / 60);
  if (hours < 24) return `${hours} hr ago`;
  const days = Math.round(hours / 24);
  return `${days} d ago`;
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

export function unitCount(order: OnlineOrder): number {
  return order.lines.reduce((sum, line) => sum + line.qty, 0);
}

export function itemSummary(order: OnlineOrder): string {
  return order.lines.map((line) => line.name).join(", ");
}

export function needsRx(order: OnlineOrder): boolean {
  return (
    Boolean(order.prescriptionUploadId) || order.lines.some((line) => line.requiresPrescription)
  );
}

export function matchesQuery(order: OnlineOrder, query: string): boolean {
  const needle = query.trim().toLowerCase();
  if (!needle) return true;
  const hay = [
    order.id,
    shortOrderId(order.id),
    order.address?.receiverName,
    order.address?.receiverPhone,
    itemSummary(order),
  ]
    .filter(Boolean)
    .join(" ")
    .toLowerCase();
  return hay.includes(needle);
}
