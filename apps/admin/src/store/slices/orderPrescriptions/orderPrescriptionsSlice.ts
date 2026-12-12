import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { orderPrescriptionsInitialState } from "./orderPrescriptionsTypes";
import {
  decideOrderPrescription,
  fetchOrderPrescription,
  fetchOrderPrescriptions,
} from "./orderPrescriptionsThunks";

const orderPrescriptionsSlice = createSlice({
  name: "orderPrescriptions",
  initialState: orderPrescriptionsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(
      builder,
      fetchOrderPrescriptions,
      (state) => state.list,
      "Could not load order prescriptions",
      {
        pending: (state, arg) => {
          state.listArgs = arg;
        },
      },
    );
    bindAsync(
      builder,
      fetchOrderPrescription,
      (state) => state.detail,
      "Could not load this order prescription",
    );
    bindAsync(
      builder,
      decideOrderPrescription,
      (state) => state.decide,
      "Could not verify this prescription",
      {
        fulfilled: (state, order) => {
          state.detail.data = order;
          state.detail.status = "succeeded";
          state.detail.error = null;
          if (state.list.data) {
            state.list.data.orders = state.list.data.orders.map((row) =>
              row.id === order.id ? order : row,
            );
          }
        },
      },
    );
  },
});

export const orderPrescriptionsReducer = orderPrescriptionsSlice.reducer;
