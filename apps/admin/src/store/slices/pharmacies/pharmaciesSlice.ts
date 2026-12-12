import { createSlice } from "@reduxjs/toolkit";
import type { OwnerDetail } from "@/libs/types/pharmacy";
import { bindAsync } from "@/store/bindAsync";
import { pharmaciesInitialState, type PharmaciesState } from "./pharmaciesTypes";
import {
  blockOwner,
  decideBlock,
  fetchFleet,
  fetchInsights,
  fetchOwner,
  fetchOwners,
  requestBlock,
  unblockOwner,
} from "./pharmaciesThunks";

function applyOwner(state: PharmaciesState, detail: OwnerDetail) {
  state.detail.data = detail;
  state.detail.status = "succeeded";
  state.detail.error = null;
}

const pharmaciesSlice = createSlice({
  name: "pharmacies",
  initialState: pharmaciesInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchOwners, (state) => state.list, "Could not load pharmacy owners", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(builder, fetchOwner, (state) => state.detail, "Could not open this pharmacy");
    bindAsync(builder, fetchFleet, (state) => state.fleet, "Could not load pharmacies");
    bindAsync(
      builder,
      fetchInsights,
      (state) => state.insights,
      "Could not load pharmacy activity",
    );
    bindAsync(builder, requestBlock, (state) => state.block, "Could not update this block", {
      fulfilled: applyOwner,
    });
    bindAsync(builder, decideBlock, (state) => state.block, "Could not update this block", {
      fulfilled: applyOwner,
    });
    bindAsync(builder, blockOwner, (state) => state.block, "Could not update this block", {
      fulfilled: applyOwner,
    });
    bindAsync(builder, unblockOwner, (state) => state.block, "Could not update this block", {
      fulfilled: applyOwner,
    });
  },
});

export const pharmaciesReducer = pharmaciesSlice.reducer;
