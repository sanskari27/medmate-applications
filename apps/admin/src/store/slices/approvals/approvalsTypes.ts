import type {
  ApprovalDetail,
  ApprovalPage,
  ReasonCodes,
  WhySecondPerson,
} from "@/libs/types/approvals";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type ApprovalsState = {
  list: AsyncState<ApprovalPage>;
  mine: AsyncState<ApprovalPage>;
  detail: AsyncState<ApprovalDetail>;
  why: AsyncState<WhySecondPerson>;
  reasonCodes: AsyncState<ReasonCodes>;
};

export const approvalsInitialState: ApprovalsState = {
  list: idle(),
  mine: idle(),
  detail: idle(),
  why: idle(),
  reasonCodes: idle(),
};
