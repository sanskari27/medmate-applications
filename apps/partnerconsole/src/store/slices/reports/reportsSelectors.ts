import type { ReportsState } from "./reportsSlice";
export const selectReport = (state: { reports: ReportsState }) => state.reports.report;
export const selectReportExport = (state: { reports: ReportsState }) => state.reports.exporting;
