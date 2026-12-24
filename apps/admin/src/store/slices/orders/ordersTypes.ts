import type { AdminOrderDetail, OrderDetail, OrderListResponse } from "@/libs/types/orders";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type OrdersState = {
  list: AsyncState<OrderListResponse>;
  detail: AsyncState<AdminOrderDetail>;
  action: AsyncState<OrderDetail>;
};

export const ordersInitialState: OrdersState = {
  list: idle(),
  detail: idle(),
  action: idle(),
};
