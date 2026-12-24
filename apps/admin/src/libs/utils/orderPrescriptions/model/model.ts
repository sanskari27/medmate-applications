import type { OrderPrescriptionFilter } from "@/libs/types/orderPrescriptions";

const FILTER_LABELS: Record<OrderPrescriptionFilter, string> = {
  pending: "Pending",
  forwarded: "Forwarded",
  rejected: "Rejected",
  all: "All",
};

export function filterLabel(filter: OrderPrescriptionFilter): string {
  return FILTER_LABELS[filter];
}

export {
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  shortId,
  statusLabel,
  statusTone,
} from "@/libs/utils/orders/model";
