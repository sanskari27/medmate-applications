import type { Paged, StatusQuery } from "@/libs/types/paged";
import type { MedicineRequestSummary, RequestStatus } from "@/libs/types/medicineRequests";

export type {
  MedicineRequestDetail,
  RequestDecision,
  RequestStatus,
  StockedMedicine,
} from "@/libs/types/medicineRequests";

export type RequestPage = Paged & { requests: MedicineRequestSummary[] };
export type RequestQuery = StatusQuery<RequestStatus>;
