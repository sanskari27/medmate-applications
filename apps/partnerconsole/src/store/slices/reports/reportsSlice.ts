import { createSlice } from "@reduxjs/toolkit";
import type { PayoutPage, PayoutStatement, ReportBody } from "@/libs/utils/reportsUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { ReportQuery } from "@/services/reports";
import { bindReports } from "./reportsThunks";

export type ReportsState = {
  report: AsyncState<ReportBody>;
  query: ReportQuery | null;
  exporting: AsyncState<null>;
  payouts: AsyncState<PayoutPage>;
  statement: AsyncState<PayoutStatement>;
  /** The last request of each list. A late answer to an older one is about another period. */
  latest: { payouts?: string; statement?: string };
};
const initialState: ReportsState = {
  report: idle(),
  query: null,
  exporting: idle(),
  payouts: idle(),
  statement: idle(),
  latest: {},
};
const slice = createSlice({
  name: "reports",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindReports(builder),
});
export const reportsReducer = slice.reducer;
