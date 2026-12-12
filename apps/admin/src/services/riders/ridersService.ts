import { request } from "@/services/api";
import type {
  RiderDetail,
  RiderPage,
  RiderStatus,
  RiderWorkRates,
} from "@/libs/utils/riders/model";
import type { ReviewBody, RiderReview } from "./ridersTypes";

export const ridersService = {
  listRiders(query: { page: number; size: number; status?: RiderStatus }) {
    const params: Record<string, string | number> = { page: query.page, size: query.size };
    if (query.status) params.status = query.status;
    return request<RiderPage>("/api/v1/admin/riders", { params });
  },
  riderDetail(accountId: string) {
    return request<RiderDetail>(`/api/v1/admin/riders/${accountId}`);
  },
  reviewRider(accountId: string, body: ReviewBody) {
    return request<RiderReview>(`/api/v1/admin/riders/${accountId}/review`, {
      method: "POST",
      body,
    });
  },
  workRates() {
    return request<RiderWorkRates>("/api/v1/admin/rider-work-rates");
  },
  saveWorkRates(body: RiderWorkRates) {
    return request<RiderWorkRates>("/api/v1/admin/rider-work-rates", { method: "PUT", body });
  },
  readFile(url: string) {
    return request<Blob>(url, { responseType: "blob" });
  },
};
