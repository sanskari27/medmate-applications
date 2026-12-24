import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { riderCashInitialState } from "./riderCashTypes";
import {
  fetchCashAccount,
  fetchCashHeld,
  fetchCashout,
  fetchCashouts,
  fetchRiderStatement,
} from "./riderCashThunks";

const riderCashSlice = createSlice({
  name: "riderCash",
  initialState: riderCashInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchCashHeld, (state) => state.held, "Could not load the cash riders hold");
    bindAsync(
      builder,
      fetchCashAccount,
      (state) => state.account,
      "Could not open the cash of this rider",
    );
    bindAsync(
      builder,
      fetchRiderStatement,
      (state) => state.statement,
      "Could not load the statement",
    );
    bindAsync(builder, fetchCashouts, (state) => state.cashouts, "Could not load cash-outs");
    bindAsync(builder, fetchCashout, (state) => state.cashout, "Could not open this cash-out");
  },
});

export const riderCashReducer = riderCashSlice.reducer;
