import type { ListView } from "@/libs/hooks/useListView";
import type { OrderSort, OrderStatusFilter, PrescriptionFilter } from "@/libs/types/orders";

export const NO_FILTERS = {
  q: "",
  status: "" as OrderStatusFilter,
  paymentMethod: "",
  paymentStatus: "",
  deliveryType: "",
  prescription: "any" as PrescriptionFilter,
  // Both are India time, as a date field writes it.
  from: "",
  to: "",
  sort: "newest" as OrderSort,
};

export type OrderView = ListView<typeof NO_FILTERS>;
