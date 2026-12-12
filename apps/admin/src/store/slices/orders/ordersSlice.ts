import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { ordersInitialState } from "./ordersTypes";
import { fetchOrder, fetchOrders } from "./ordersThunks";

const ordersSlice = createSlice({
  name: "orders",
  initialState: ordersInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchOrders, (state) => state.list, "Could not load orders", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(builder, fetchOrder, (state) => state.detail, "Could not load this order");
  },
});
export const ordersReducer = ordersSlice.reducer;
