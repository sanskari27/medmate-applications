import { createSelector } from "@reduxjs/toolkit";
import type { OnlineOrdersState } from "./onlineOrdersSlice";
export const selectOnlineOrders = (state: { onlineOrders: OnlineOrdersState }) =>
  state.onlineOrders.list;
export const selectOnlineOrderRows = createSelector(selectOnlineOrders, (list) =>
  Array.isArray(list.data) ? list.data : [],
);
export const selectOnlineOrder = (state: { onlineOrders: OnlineOrdersState }) =>
  state.onlineOrders.detail;
export const selectOnlineOrderSave = (state: { onlineOrders: OnlineOrdersState }) =>
  state.onlineOrders.save;
export const selectPastOrders = (state: { onlineOrders: OnlineOrdersState }) =>
  state.onlineOrders.past;
export const selectOnlineOrdersOpening = (state: { onlineOrders: OnlineOrdersState }) =>
  state.onlineOrders.opening;
export const selectOnlineOrdersOpen = (state: { onlineOrders: OnlineOrdersState }) =>
  state.onlineOrders.open;
