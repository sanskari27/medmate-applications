import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { DashboardQuery, DashboardSnapshot } from "@/libs/utils/dashboardUtils/model";
import { beginList, fail, rejectedText, succeed } from "@/libs/types/asyncState";
import { attempt } from "@/store/attempt";
import * as api from "@/services/dashboard";
import type { DashboardState } from "./dashboardSlice";

export const loadDashboard = createAsyncThunk<
  DashboardSnapshot,
  DashboardQuery | string,
  { rejectValue: string }
>("dashboard/loadDashboard", (query, thunkApi) =>
  attempt(() => api.readDashboard(query), "Could not load dashboard", thunkApi.rejectWithValue),
);

export function bindDashboardState(builder: ActionReducerMapBuilder<DashboardState>) {
  builder
    .addCase(loadDashboard.pending, (state) => {
      beginList(state.snapshot);
    })
    .addCase(loadDashboard.fulfilled, (state, action) => {
      succeed(state.snapshot, action.payload);
    })
    .addCase(loadDashboard.rejected, (state, action) => {
      fail(state.snapshot, rejectedText(action.payload, "Could not load dashboard"));
    });
}
