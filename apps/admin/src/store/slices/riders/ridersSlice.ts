import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { ridersInitialState } from "./ridersTypes";
import {
  fetchRider,
  fetchRiders,
  fetchWorkRates,
  reviewRider,
  saveWorkRates,
} from "./ridersThunks";

const ridersSlice = createSlice({
  name: "riders",
  initialState: ridersInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchRiders, (state) => state.list, "Could not load riders", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(builder, fetchRider, (state) => state.detail, "Could not open this rider");
    bindAsync(builder, fetchWorkRates, (state) => state.rates, "Rates could not be loaded");
    bindAsync(builder, reviewRider, (state) => state.review, "Could not save this decision");
    bindAsync(builder, saveWorkRates, (state) => state.saveRates, "Rates could not be saved", {
      fulfilled: (state, rates) => {
        state.rates.data = rates;
        state.rates.status = "succeeded";
        state.rates.error = null;
      },
    });
  },
});

export const ridersReducer = ridersSlice.reducer;
