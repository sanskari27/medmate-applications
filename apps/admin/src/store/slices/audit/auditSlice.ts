import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { fetchAudit, fetchAuditRow, fetchHistory, fetchSensitiveViews } from "./auditThunks";
import { auditInitialState } from "./auditTypes";

const slice = createSlice({
  name: "audit",
  initialState: auditInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchAudit, (state) => state.list, "Could not load the audit log");
    bindAsync(builder, fetchAuditRow, (state) => state.detail, "Could not open this row");
    bindAsync(builder, fetchHistory, (state) => state.history, "Could not load the history");
    bindAsync(builder, fetchSensitiveViews, (state) => state.views, "Could not load the views");
  },
});

export const auditReducer = slice.reducer;
