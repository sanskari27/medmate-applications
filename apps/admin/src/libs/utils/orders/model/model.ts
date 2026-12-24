import type {
  DeliveryType,
  OrderSort,
  OrderStatus,
  PaymentMethod,
  PaymentStatus,
  PrescriptionFilter,
} from "@/libs/types/orders";
import type { Tone } from "@/libs/types/tone";
import { displayDateTime, isoToKolkataInput, kolkataInputToIso } from "@/libs/utils/dateUtils";
import { rupees } from "@/libs/utils/rupees";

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

/** "RIDER_ON_THE_WAY" reads "Rider on the way". */
export function statusLabel(status: string): string {
  const words = status.toLowerCase().replaceAll("_", " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}

export function statusTone(status: string): Tone {
  switch (status) {
    case "CONFIRMATION_PENDING":
    case "PRESCRIPTION_PENDING":
    case "PAYMENT_PENDING":
      return "warn";
    case "CANCELLED":
      return "bad";
    case "DELIVERED":
      return "good";
    case "ASSIGNING_RIDER":
    case "RIDER_ASSIGNED":
    case "RIDER_ARRIVED_PHARMACY":
    case "RIDER_ON_THE_WAY":
    case "RIDER_ARRIVED_CUSTOMER":
      return "info";
    default:
      return "quiet";
  }
}

export function deliveryLabel(value: string): string {
  return statusLabel(value);
}

export function paymentLabel(value: string): string {
  if (value === "COD") return "Cash on delivery";
  if (value === "UPI") return "UPI";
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
  return rupees(value);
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
