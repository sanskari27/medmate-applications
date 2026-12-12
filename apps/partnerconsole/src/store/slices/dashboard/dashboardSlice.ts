import type { DashboardSnapshot } from "@/libs/utils/dashboardUtils/model";
import { createSlice } from "@reduxjs/toolkit";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindDashboardState } from "./dashboardThunks";

export type DashboardState = {
  snapshot: AsyncState<DashboardSnapshot>;
  save: AsyncState<null>;
};

const initialState: DashboardState = {
  snapshot: idle(),
  save: idle(),
};

const slice = createSlice({
  name: "dashboard",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindDashboardState(builder),
});

export const dashboardReducer = slice.reducer;
