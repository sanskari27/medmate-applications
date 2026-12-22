import { request } from "@/services/api";
import type {
  DecisionBody,
  PrescriptionDetail,
  PrescriptionStatus,
} from "@/libs/types/prescriptions";
import type { PrescriptionPage } from "./prescriptionsTypes";

export const prescriptionsService = {
  list(status: PrescriptionStatus | "all") {
    return request<PrescriptionPage>("/api/v1/prescription-uploads", {
      params: status === "all" ? undefined : { status },
    });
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
