import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { leadsInitialState } from "./leadsTypes";
import { fetchLead, fetchLeads, markLead } from "./leadsThunks";
const slice = createSlice({
  name: "leads",
  initialState: leadsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchLeads, (state) => state.list, "Could not load leads", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(builder, fetchLead, (state) => state.detail, "Could not open this lead");
    bindAsync(builder, markLead, (state) => state.mark, "Could not update this lead", {
      fulfilled: (state, payload) => {
        state.detail.data = payload;
        state.detail.status = "succeeded";
        state.detail.error = null;
        const lead = payload.lead;
        if (state.list.data) {
          state.list.data.leads = state.list.data.leads.map((row) =>
            row.id === lead.id ? { ...row, ...lead } : row,
          );
        }
      },
    });
  },
});
export const leadsReducer = slice.reducer;
