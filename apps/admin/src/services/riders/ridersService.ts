import { request } from "@/services/api";
import type { ApprovalReceipt } from "@/libs/types/approvals";
import type {
  RiderDetail,
  RiderFilter,
  RiderPage,
  RiderWorkRates,
  StaffWorkRates,
} from "@/libs/utils/riders/model";
import type { ReviewBody, RiderNumber, RiderReview } from "./ridersTypes";

export const ridersService = {
  listRiders(query: { page: number; size: number; status?: RiderFilter }) {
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
  /** One identity or bank number in full. Never put it in the store. */
  async number(accountId: string, field: RiderNumber, reason: string) {
    const { value } = await request<{ value: string }>(`/api/v1/admin/riders/${accountId}/number`, {
      method: "POST",
      body: { field, reason },
    });
    return value;
  },
  workRates() {
    return request<StaffWorkRates>("/api/v1/admin/rider-work-rates");
  },
  /** Sends new rates to a second person. */
  askForRates(body: RiderWorkRates & { reason: string }) {
    return request<ApprovalReceipt>("/api/v1/admin/rider-work-rates/approval", {
      method: "POST",
      body,
    });
  },
  /** After a call to the rider: use the new payout details, or go back to the old ones. */
  decideBankChange(
    accountId: string,
    changeId: string,
    decision: "confirm" | "refuse",
    reason: string,
  ) {
    return request<RiderDetail>(
      `/api/v1/admin/riders/${accountId}/bank-change/${changeId}/${decision}`,
      { method: "POST", body: { reason } },
    );
  },
  readFile(url: string) {
    return request<Blob>(url, { responseType: "blob" });
  },
};
