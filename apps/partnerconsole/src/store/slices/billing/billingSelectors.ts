import type { BillingState } from "./billingSlice";

export const selectBilling = (state: { billing: BillingState }) => state.billing;
export const selectPosting = (state: { billing: BillingState }) => state.billing.posting;

export function saleHasData(state: BillingState) {
  return (
    state.lines.length > 0 ||
    state.patientName.trim() !== "" ||
    state.patientPhone.trim() !== "" ||
    state.prescribedBy.trim() !== "" ||
    state.prescriptionNumber.trim() !== "" ||
    state.discountType !== "none" ||
    state.discountValue !== 0 ||
    state.posted !== null
  );
}
