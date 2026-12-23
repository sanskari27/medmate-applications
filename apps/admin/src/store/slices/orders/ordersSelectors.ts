import type { OrdersState } from "./ordersTypes";
type Tree = { orders: OrdersState };
export const selectOrders = (state: Tree) => state.orders.list;
export const selectOrder = (state: Tree) => state.orders.detail;
export const selectOrderAction = (state: Tree) => state.orders.action;
