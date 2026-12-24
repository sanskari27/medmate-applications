import { createSlice } from "@reduxjs/toolkit";
import { showRecord } from "@/libs/types/asyncState";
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
        fulfilled: (state, order) => showRecord(state.detail, order.id, order),
      },
    );
  },
});

export const orderPrescriptionsReducer = orderPrescriptionsSlice.reducer;
