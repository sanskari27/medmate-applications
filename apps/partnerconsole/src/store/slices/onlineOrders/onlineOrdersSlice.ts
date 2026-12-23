import { createSlice } from "@reduxjs/toolkit";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindOnlineOrders } from "./onlineOrdersThunks";

export type OnlineOrdersState = {
  list: AsyncState<OnlineOrder[]>;
  detail: AsyncState<OnlineOrder>;
  detailId: string | null;
  save: AsyncState<null>;
  past: AsyncState<OnlineOrder[]>;
  opening: AsyncState<null>;
  // Null until the server answers.
  open: boolean | null;
};
const initialState: OnlineOrdersState = {
  list: idle(),
  detail: idle(),
  detailId: null,
  save: idle(),
  past: idle(),
  opening: idle(),
  open: null,
};
const slice = createSlice({
  name: "onlineOrders",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindOnlineOrders(builder),
});
export const onlineOrdersReducer = slice.reducer;
