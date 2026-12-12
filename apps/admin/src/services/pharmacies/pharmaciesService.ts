import { request } from "@/services/api";
import type { OwnerDetail, PharmacyFleet, PharmacyInsights } from "@/libs/types/pharmacy";
import type { OwnerList } from "./pharmaciesTypes";

export const pharmaciesService = {
  listOwners(query: { page: number; size: number }) {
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
  requestBlock(id: string, reason: string) {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/block-requests`, {
      method: "POST",
      body: { reason },
    });
  },
  decideBlock(id: string, requestId: string, decision: "approve" | "reject") {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/block-requests/${requestId}/decision`, {
      method: "POST",
      body: { decision },
    });
  },
  blockOwner(id: string) {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/block`, { method: "POST" });
  },
  unblockOwner(id: string) {
    return request<OwnerDetail>(`/pharmacy-owners/${id}/unblock`, { method: "POST" });
  },
  readDocument(url: string) {
    return request<Blob>(url, { responseType: "blob" });
  },
};
