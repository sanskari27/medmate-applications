import { request } from "@/services/api";
import type { CodedReason } from "@/libs/types/approvals";
import type {
  OwnerDetail,
  OwnerQuery,
  PharmacyFleet,
  PharmacyInsights,
} from "@/libs/types/pharmacy";
import type { OwnerList } from "./pharmaciesTypes";

export const pharmaciesService = {
  listOwners(query: OwnerQuery) {
    return request<OwnerList>("/pharmacy-owners", { params: query });
  },
  ownerDetail(id: string) {
    return request<OwnerDetail>(`/pharmacy-owners/${id}`);
  },
  fleet() {
    return request<PharmacyFleet>("/pharmacy-insights");
  },
  insights(id: string, range: string) {
    return request<PharmacyInsights>(`/pharmacy-insights/${id}`, { params: { range } });
  },
  requestBlock(id: string, reason: CodedReason) {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/block-requests`, {
      method: "POST",
      body: reason,
    });
  },
  decideBlock(id: string, requestId: string, decision: "approve" | "reject") {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/block-requests/${requestId}/decision`, {
      method: "POST",
      body: { decision },
    });
  },
  blockOwner(id: string, reason: CodedReason) {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/block`, {
      method: "POST",
      body: reason,
    });
  },
  unblockOwner(id: string, reason: string) {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/unblock`, {
      method: "POST",
      body: { reason },
    });
  },
  /** One tax or licence number in full. Never put it in the store. */
  async number(id: string, field: string, reason: string) {
    const { value } = await request<{ value: string }>(`/pharmacy-owners/${id}/number`, {
      method: "POST",
      body: { field, reason },
    });
    return value;
  },
  readDocument(url: string) {
    return request<Blob>(url, { responseType: "blob" });
  },
};
