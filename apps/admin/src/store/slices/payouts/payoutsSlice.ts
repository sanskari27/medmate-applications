import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { payoutsInitialState } from "./payoutsTypes";
import { exportPayouts, fetchPayouts, fetchPayoutShops, payPayouts } from "./payoutsThunks";

const payoutsSlice = createSlice({
  name: "payouts",
  initialState: payoutsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchPayouts, (state) => state.list, "Could not load payouts", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(
      builder,
      fetchPayoutShops,
      (state) => state.shops,
      "Pharmacy names could not be loaded",
    );
    bindAsync(builder, exportPayouts, (state) => state.csv, "Could not export the payouts");
    bindAsync(builder, payPayouts, (state) => state.pay, "Could not mark these payouts as paid");
  },
});

export const payoutsReducer = payoutsSlice.reducer;
