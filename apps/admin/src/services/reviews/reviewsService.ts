import { request } from "@/services/api";
import type { ApplicationDetail, DecisionBody } from "@/libs/types/reviews";
import type { DecisionRoute } from "@/libs/utils/reviews/reviewModel";
import type { ApplicationPage } from "./reviewsTypes";

export const reviewsService = {
  listApplications(query: { page: number; size: number }) {
    return request<ApplicationPage>("/pharmacy-applications", { params: query });
  },
  applicationDetail(id: string) {
    return request<ApplicationDetail>(`/pharmacy-applications/${id}`);
  },
  decide(id: string, route: DecisionRoute, body: DecisionBody) {
    return request<unknown>(`/pharmacy-applications/${id}/${route}`, { method: "POST", body });
  },
  readDocument(url: string) {
    return request<Blob>(url, { responseType: "blob" });
  },
};
