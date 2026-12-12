import type { MedicineRequestSummary } from "@/libs/types/medicineRequests";

export type {
  MedicineRequestDetail,
  RequestDecision,
  RequestStatus,
  StockedMedicine,
} from "@/libs/types/medicineRequests";

export type RequestPage = { requests: MedicineRequestSummary[] };
