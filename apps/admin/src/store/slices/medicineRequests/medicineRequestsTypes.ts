import type { MedicineRequestDetail, RequestStatus } from "@/libs/types/medicineRequests";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { RequestPage } from "@/services/medicineRequests";
export type MedicineRequestsState = {
  list: AsyncState<RequestPage>;
  listArgs: RequestStatus | "all" | null;
  detail: AsyncState<MedicineRequestDetail>;
  decide: AsyncState<MedicineRequestDetail>;
};
export const medicineRequestsInitialState: MedicineRequestsState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  decide: idle(),
};
