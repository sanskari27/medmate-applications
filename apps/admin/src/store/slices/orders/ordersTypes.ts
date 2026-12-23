import type {
  AdminOrderDetail,
  OrderDetail,
  OrderListQuery,
  OrderListResponse,
} from "@/libs/types/orders";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type OrdersState = {
  list: AsyncState<OrderListResponse>;
  listArgs: OrderListQuery | null;
  detail: AsyncState<AdminOrderDetail>;
  action: AsyncState<OrderDetail>;
};

export const ordersInitialState: OrdersState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  action: idle(),
};
