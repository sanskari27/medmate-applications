import type { ApprovalsState } from "./approvalsTypes";

type Tree = { approvals: ApprovalsState };

export const selectApprovals = (state: Tree) => state.approvals.list;
export const selectMyRequests = (state: Tree) => state.approvals.mine;
export const selectApproval = (state: Tree) => state.approvals.detail;
export const selectWhy = (state: Tree) => state.approvals.why;
export const selectReasonCodes = (state: Tree) => state.approvals.reasonCodes;
