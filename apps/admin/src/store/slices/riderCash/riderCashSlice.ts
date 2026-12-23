import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { riderCashInitialState } from "./riderCashTypes";
import { decideCashout, fetchCashHeld, fetchCashouts, recordDeposit } from "./riderCashThunks";

const riderCashSlice = createSlice({
  name: "riderCash",
  initialState: riderCashInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchCashHeld, (state) => state.held, "Could not load the cash riders hold");
    bindAsync(builder, fetchCashouts, (state) => state.cashouts, "Could not load cash-outs");
    bindAsync(builder, recordDeposit, (state) => state.deposit, "Could not record this deposit");
    bindAsync(builder, decideCashout, (state) => state.decision, "Could not save this decision");
  },
});

export const riderCashReducer = riderCashSlice.reducer;
