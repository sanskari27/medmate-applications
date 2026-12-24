import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import {
  fetchApproval,
  fetchApprovals,
  fetchMyRequests,
  fetchReasonCodes,
  fetchWhy,
} from "./approvalsThunks";
import { approvalsInitialState } from "./approvalsTypes";

const slice = createSlice({
  name: "approvals",
  initialState: approvalsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchApprovals, (state) => state.list, "Could not load the requests");
    bindAsync(builder, fetchMyRequests, (state) => state.mine, "Could not load your requests");
    bindAsync(builder, fetchApproval, (state) => state.detail, "Could not open this request");
    bindAsync(
      builder,
      fetchWhy,
      (state) => state.why,
      "Could not load why a second person is needed",
    );
    bindAsync(
      builder,
      fetchReasonCodes,
      (state) => state.reasonCodes,
      "Could not load the reasons. Go back and try again.",
    );
  },
});

export const approvalsReducer = slice.reducer;
