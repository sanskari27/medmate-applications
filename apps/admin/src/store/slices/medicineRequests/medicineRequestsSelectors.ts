import type { MedicineRequestsState } from "./medicineRequestsTypes";
type Tree = { medicineRequests: MedicineRequestsState };
export const selectMedicineRequests = (state: Tree) => state.medicineRequests.list;
export const selectMedicineRequest = (state: Tree) => state.medicineRequests.detail;
export const selectRequestMedicines = (state: Tree) => state.medicineRequests.medicines;
export const selectRequestDecision = (state: Tree) => state.medicineRequests.decide;
