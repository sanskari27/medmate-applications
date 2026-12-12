import { createSlice } from "@reduxjs/toolkit";
import type { ReportBody } from "@/libs/utils/reportsUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { ReportQuery } from "@/services/reports";
import { bindReports } from "./reportsThunks";

export type ReportsState = {
  report: AsyncState<ReportBody>;
  query: ReportQuery | null;
  exporting: AsyncState<null>;
};
const initialState: ReportsState = { report: idle(), query: null, exporting: idle() };
const slice = createSlice({
  name: "reports",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindReports(builder),
});
export const reportsReducer = slice.reducer;
