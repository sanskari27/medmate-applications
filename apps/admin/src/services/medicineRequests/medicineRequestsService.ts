import { request } from "@/services/api";
import type {
  MedicineRequestDetail,
  RequestDecision,
  RequestStatus,
  StockedMedicine,
} from "@/libs/types/medicineRequests";
import type { RequestPage } from "./medicineRequestsTypes";

export const medicineRequestsService = {
  list(status: RequestStatus | "all") {
    return request<RequestPage>("/api/v1/medicine-requests", {
      params: status === "all" ? undefined : { status },
    });
  },
  detail(id: string) {
    return request<MedicineRequestDetail>(`/api/v1/medicine-requests/${id}`);
  },
  searchMedicines(q: string) {
    return request<{ medicines: StockedMedicine[] }>("/api/v1/medicine-requests/medicines", {
      params: { q },
    });
  },
  decide(id: string, body: RequestDecision) {
    return request<MedicineRequestDetail>(`/api/v1/medicine-requests/${id}/decision`, {
      method: "POST",
      body,
    });
  },
};
