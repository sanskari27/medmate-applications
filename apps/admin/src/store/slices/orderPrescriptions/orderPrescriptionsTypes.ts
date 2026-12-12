import type {
  OrderPrescriptionFilter,
  StaffOrder,
  StaffOrderList,
} from "@/libs/types/orderPrescriptions";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type OrderPrescriptionsState = {
  list: AsyncState<StaffOrderList>;
  listArgs: OrderPrescriptionFilter | null;
  detail: AsyncState<StaffOrder>;
  decide: AsyncState<StaffOrder>;
};

export const orderPrescriptionsInitialState: OrderPrescriptionsState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  decide: idle(),
};
