import { createSlice } from "@reduxjs/toolkit";
import type { OnlineOrder, OnlineOrderList } from "@/libs/utils/onlineOrdersUtils/types";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindOnlineOrders } from "./onlineOrdersThunks";

export type OnlineOrdersState = {
  list: AsyncState<OnlineOrderList>;
  detail: AsyncState<OnlineOrder>;
  detailId: string | null;
  save: AsyncState<null>;
};
const initialState: OnlineOrdersState = {
  list: idle(),
  detail: idle(),
  detailId: null,
  save: idle(),
};
const slice = createSlice({
  name: "onlineOrders",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindOnlineOrders(builder),
});
export const onlineOrdersReducer = slice.reducer;
