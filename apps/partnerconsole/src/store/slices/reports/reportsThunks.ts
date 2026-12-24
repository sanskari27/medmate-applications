import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { PayoutPage, PayoutStatement, ReportBody } from "@/libs/utils/reportsUtils/model";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import {
  exportReport,
  exportStatement,
  listPayouts,
  readReport,
  readStatement,
  type PayoutQuery,
  type ReportQuery,
  type StatementQuery,
} from "@/services/reports";
import { attempt } from "@/store/attempt";
import type { ReportsState } from "./reportsSlice";

export const loadReport = createAsyncThunk<ReportBody, ReportQuery, { rejectValue: string }>(
  "reports/load",
  (query, thunkApi) =>
    attempt(() => readReport(query), "Could not load this report", thunkApi.rejectWithValue),
);

export const exportReportRequest = createAsyncThunk<string, ReportQuery, { rejectValue: string }>(
  "reports/export",
  (query, thunkApi) =>
    attempt(() => exportReport(query), "Could not download this report", thunkApi.rejectWithValue),
);

export const loadPayouts = createAsyncThunk<PayoutPage, PayoutQuery, { rejectValue: string }>(
  "reports/payouts",
  (query, thunkApi) =>
    attempt(() => listPayouts(query), "Could not load payouts", thunkApi.rejectWithValue),
);

export const loadStatement = createAsyncThunk<
  PayoutStatement,
  StatementQuery,
  { rejectValue: string }
>("reports/statement", (query, thunkApi) =>
  attempt(() => readStatement(query), "Could not load the statement", thunkApi.rejectWithValue),
);

export const exportStatementRequest = createAsyncThunk<
  string,
  StatementQuery,
  { rejectValue: string }
>("reports/statementExport", (query, thunkApi) =>
  attempt(
    () => exportStatement(query),
    "Could not download the statement",
    thunkApi.rejectWithValue,
  ),
);

export function bindReports(builder: ActionReducerMapBuilder<ReportsState>) {
  builder
    .addCase(loadReport.pending, (state, action) => {
      if (state.query?.id !== action.meta.arg.id)
        state.report = { data: null, status: "loading", error: null };
      else beginList(state.report);
      state.query = action.meta.arg;
    })
    .addCase(loadReport.fulfilled, (state, action) => succeed(state.report, action.payload))
    .addCase(loadReport.rejected, (state, action) => {
      fail(state.report, rejectedText(action.payload, "Could not load this report"));
    })
    .addCase(loadPayouts.pending, (state, action) => {
      state.latest.payouts = action.meta.requestId;
      beginList(state.payouts);
    })
    .addCase(loadPayouts.fulfilled, (state, action) => {
      if (state.latest.payouts !== action.meta.requestId) return;
      succeed(state.payouts, action.payload);
    })
    .addCase(loadPayouts.rejected, (state, action) => {
      if (state.latest.payouts !== action.meta.requestId) return;
      fail(state.payouts, rejectedText(action.payload, "Could not load payouts"));
    })
    .addCase(loadStatement.pending, (state, action) => {
      state.latest.statement = action.meta.requestId;
      state.statement = { data: null, status: "loading", error: null };
    })
    .addCase(loadStatement.fulfilled, (state, action) => {
      if (state.latest.statement !== action.meta.requestId) return;
      succeed(state.statement, action.payload);
    })
    .addCase(loadStatement.rejected, (state, action) => {
      if (state.latest.statement !== action.meta.requestId) return;
      fail(state.statement, rejectedText(action.payload, "Could not load the statement"));
    })
    .addCase(exportReportRequest.pending, (state) => beginTask(state.exporting))
    .addCase(exportReportRequest.fulfilled, (state) => succeedTask(state.exporting))
    .addCase(exportReportRequest.rejected, (state, action) => {
      fail(state.exporting, rejectedText(action.payload, "Could not download this report"));
    });
}
