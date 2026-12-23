import type {
  DeliveryType,
  OrderSort,
  OrderStatus,
  PaymentMethod,
  PaymentStatus,
  PrescriptionFilter,
} from "@/libs/types/orders";
import { displayDateTime, isoToKolkataInput, kolkataInputToIso } from "@/libs/utils/dateUtils";

export const ORDER_STATUSES: OrderStatus[] = [
  "PAYMENT_PENDING",
  "PRESCRIPTION_PENDING",
  "CONFIRMATION_PENDING",
  "ASSIGNING_RIDER",
  "RIDER_ASSIGNED",
  "RIDER_ARRIVED_PHARMACY",
  "RIDER_ON_THE_WAY",
  "RIDER_ARRIVED_CUSTOMER",
  "DELIVERED",
  "CANCELLED",
];

export const PAYMENT_STATUSES: PaymentStatus[] = [
  "NOT_REQUIRED",
  "PENDING",
  "PAID",
  "FAILED",
  "REFUNDED",
];
export const PAYMENT_METHODS: PaymentMethod[] = ["COD", "CARD", "UPI"];
export const DELIVERY_TYPES: DeliveryType[] = ["INSTANT", "STANDARD"];
export const PRESCRIPTION_FILTERS: PrescriptionFilter[] = ["any", "required", "none"];
export const ORDER_SORTS: OrderSort[] = ["newest", "oldest", "payable"];

/** Staff may cancel an order, or renew its delivery code, until it is closed. */
export function canCancelOrder(status: string): boolean {
  return status !== "DELIVERED" && status !== "CANCELLED";
}

/** Another rider can be found only until the parcel leaves the pharmacy. */
export function canReassignOrder(status: string): boolean {
  return ["ASSIGNING_RIDER", "RIDER_ASSIGNED", "RIDER_ARRIVED_PHARMACY"].includes(status);
}

/** Page numbers to read. An older order gives no count and has one page. */
export function prescriptionPages(count: number | undefined): number[] {
  return Array.from({ length: Math.max(count ?? 1, 1) }, (_, page) => page);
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
    case "PAYMENT_PENDING":
      return "bg-amber-bg text-gold-d";
    case "CANCELLED":
      return "bg-rose-bg text-rose";
    case "DELIVERED":
      return "bg-wash text-mid";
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
  return statusLabel(value);
}

export function paymentLabel(value: string): string {
  return statusLabel(value);
}

export function prescriptionFilterLabel(filter: PrescriptionFilter): string {
  switch (filter) {
    case "required":
      return "Rx required";
    case "none":
      return "No Rx";
    default:
      return "Any Rx";
  }
}

export function sortLabel(sort: OrderSort): string {
  switch (sort) {
    case "oldest":
      return "Oldest first";
    case "payable":
      return "Highest payable";
    default:
      return "Newest first";
  }
}

export function formatWhen(value: string): string {
  const formatted = displayDateTime(value);
  return formatted === "—" ? value : formatted;
}

export function money(value: string | null | undefined): string {
  if (!value) return "—";
  return `₹${value}`;
}

export function shortId(id: string): string {
  return id.replace(/-/g, "").slice(0, 6).toUpperCase();
}

/** Convert a datetime-local value to an ISO instant for the API. */
export function localInputToIso(value: string): string | undefined {
  return kolkataInputToIso(value);
}

/** Convert an ISO instant to a datetime-local input value. */
export function isoToLocalInput(value: string | undefined): string {
  return isoToKolkataInput(value);
}
