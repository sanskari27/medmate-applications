import type { PrescriptionsState } from "./prescriptionsTypes";
type Tree = { prescriptions: PrescriptionsState };
export const selectPrescriptions = (state: Tree) => state.prescriptions.list;
export const selectPrescription = (state: Tree) => state.prescriptions.detail;
export const selectPrescriptionMedicines = (state: Tree) => state.prescriptions.medicines;
export const selectPrescriptionDecision = (state: Tree) => state.prescriptions.decide;
