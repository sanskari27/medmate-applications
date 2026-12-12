import type { DashboardState } from "./dashboardSlice";

export const selectDashboard = (state: { dashboard: DashboardState }) => state.dashboard.snapshot;
export const selectDashboardSave = (state: { dashboard: DashboardState }) => state.dashboard.save;
