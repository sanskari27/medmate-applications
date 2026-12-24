import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import { approvalsService } from "@/services/approvals";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectApproval } from "./approvalsSelectors";

export const fetchApprovals = loadThunk(
  "approvals/fetchList",
  approvalsService.list,
  "Could not load the requests",
);
export const fetchMyRequests = loadThunk(
  "approvals/fetchMine",
  approvalsService.mine,
  "Could not load your requests",
);
export const fetchApproval = loadThunk(
  "approvals/fetchOne",
  approvalsService.detail,
  "Could not open this request",
);
export const fetchWhy = loadThunk(
  "approvals/fetchWhy",
  approvalsService.why,
  "Could not load why a second person is needed",
);
export const fetchReasonCodes = loadThunk(
  "approvals/fetchReasonCodes",
  (_unused: void) => approvalsService.reasonCodes(),
  "Could not load the reasons. Go back and try again.",
);

export type ApprovalDecision = "approve" | "reject" | "withdraw";

export const decideApproval = createAsyncThunk(
  "approvals/decide",
  async (arg: { id: string; decision: ApprovalDecision; reason: string }, api) => {
    try {
      if (arg.decision === "reject") await approvalsService.reject(arg.id, arg.reason);
      else await approvalsService[arg.decision](arg.id);
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this decision"));
    } finally {
      // Also after a refusal, because the request has then often changed or failed.
      await api.dispatch(reloadRecord(fetchApproval, selectApproval, arg.id));
    }
  },
);
