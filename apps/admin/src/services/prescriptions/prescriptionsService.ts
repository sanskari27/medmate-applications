import { request } from "@/services/api";
import type {
  DecisionBody,
  PrescriptionDetail,
  PrescriptionStatus,
  StockedMedicine,
} from "@/libs/types/prescriptions";
import type { PrescriptionPage } from "./prescriptionsTypes";

export const prescriptionsService = {
  list(status: PrescriptionStatus | "all") {
    return request<PrescriptionPage>("/api/v1/prescription-uploads", {
      params: status === "all" ? undefined : { status },
    });
  },
  detail(id: string) {
    return request<PrescriptionDetail>(`/api/v1/prescription-uploads/${id}`);
  },
  searchMedicines(q: string) {
    return request<{ medicines: StockedMedicine[] }>("/api/v1/prescription-uploads/medicines", {
      params: { q },
    });
  },
  decide(id: string, body: DecisionBody) {
    return request<PrescriptionDetail>(`/api/v1/prescription-uploads/${id}/decision`, {
      method: "POST",
      body,
    });
  },
  readFile(id: string) {
    return request<Blob>(`/api/v1/prescription-uploads/${id}/file`, { responseType: "blob" });
  },
};
