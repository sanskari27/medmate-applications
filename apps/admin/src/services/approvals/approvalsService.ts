import { request } from "@/services/api";
import type {
  ApprovalDetail,
  ApprovalPage,
  ApprovalQuery,
  ApprovalRequest,
  ReasonCodes,
  WhyQuery,
  WhySecondPerson,
} from "@/libs/types/approvals";

const PATH = "/api/v1/admin/approvals";

function params({ state, ...page }: ApprovalQuery) {
  return state ? { ...page, state } : page;
}

export const approvalsService = {
  /** Every request, for an admin. */
  list(query: ApprovalQuery) {
    return request<ApprovalPage>(PATH, { params: params(query) });
  },
  /** The requests of the signed-in person. */
  mine(query: ApprovalQuery) {
    return request<ApprovalPage>(`${PATH}/mine`, { params: params(query) });
  },
  /** Why an action would need a second person now, before somebody asks for it. */
  why(query: WhyQuery) {
    return request<WhySecondPerson>(`${PATH}/why`, { params: query });
  },
  detail(id: string) {
    return request<ApprovalDetail>(`${PATH}/${id}`);
  },
  approve(id: string) {
    return request<ApprovalDetail>(`${PATH}/${id}/approve`, { method: "POST" });
  },
  reject(id: string, reason: string) {
    return request<ApprovalDetail>(`${PATH}/${id}/reject`, { method: "POST", body: { reason } });
  },
  withdraw(id: string) {
    return request<ApprovalRequest>(`${PATH}/${id}/withdraw`, { method: "POST" });
  },
  reasonCodes() {
    return request<ReasonCodes>("/api/v1/admin/reason-codes");
  },
};
