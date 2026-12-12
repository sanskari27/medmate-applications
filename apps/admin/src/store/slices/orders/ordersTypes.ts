import type { AdminOrderDetail, OrderListQuery, OrderListResponse } from "@/libs/types/orders";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type OrdersState = {
  list: AsyncState<OrderListResponse>;
  listArgs: OrderListQuery | null;
  detail: AsyncState<AdminOrderDetail>;
};

export const ordersInitialState: OrdersState = { list: idle(), listArgs: null, detail: idle() };
