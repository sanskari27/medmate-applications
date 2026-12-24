import type { StaffOrder, StaffOrderList } from "@/libs/types/orderPrescriptions";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type OrderPrescriptionsState = {
  list: AsyncState<StaffOrderList>;
  detail: AsyncState<StaffOrder>;
  decide: AsyncState<StaffOrder>;
};

export const orderPrescriptionsInitialState: OrderPrescriptionsState = {
  list: idle(),
  detail: idle(),
  decide: idle(),
};
