import { request } from "@/services/api";
import type { DecisionBody, PrescriptionDetail } from "@/libs/types/prescriptions";
import type { PrescriptionPage, PrescriptionQuery } from "./prescriptionsTypes";

export const prescriptionsService = {
  list({ status, ...page }: PrescriptionQuery) {
    return request<PrescriptionPage>("/api/v1/prescription-uploads", {
      params: status === "all" ? page : { ...page, status },
    });
  },
  detail(id: string) {
    return request<PrescriptionDetail>(`/api/v1/prescription-uploads/${id}`);
  },
  decide(id: string, body: DecisionBody) {
    return request<PrescriptionDetail>(`/api/v1/prescription-uploads/${id}/decision`, {
      method: "POST",
      body,
    });
  },
  readFile(id: string, page = 0) {
    const suffix = page === 0 ? "" : `/${page}`;
    return request<Blob>(`/api/v1/prescription-uploads/${id}/file${suffix}`, {
      responseType: "blob",
    });
  },
};
