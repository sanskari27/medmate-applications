import type { MedicineRequestDetail } from "@/libs/types/medicineRequests";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { RequestPage } from "@/services/medicineRequests";
export type MedicineRequestsState = {
  list: AsyncState<RequestPage>;
  detail: AsyncState<MedicineRequestDetail>;
  decide: AsyncState<MedicineRequestDetail>;
};
export const medicineRequestsInitialState: MedicineRequestsState = {
  list: idle(),
  detail: idle(),
  decide: idle(),
};
