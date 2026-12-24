import { request } from "@/services/api";
import type { MedicineRequestDetail, RequestDecision } from "@/libs/types/medicineRequests";
import type { RequestPage, RequestQuery } from "./medicineRequestsTypes";

export const medicineRequestsService = {
  list({ status, ...page }: RequestQuery) {
    return request<RequestPage>("/api/v1/medicine-requests", {
      params: status === "all" ? page : { ...page, status },
    });
  },
  detail(id: string) {
    return request<MedicineRequestDetail>(`/api/v1/medicine-requests/${id}`);
  },
  decide(id: string, body: RequestDecision) {
    return request<MedicineRequestDetail>(`/api/v1/medicine-requests/${id}/decision`, {
      method: "POST",
      body,
    });
  },
};
