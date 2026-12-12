import type { BillingState } from "./billingSlice";

export const selectBilling = (state: { billing: BillingState }) => state.billing;
export const selectPosting = (state: { billing: BillingState }) => state.billing.posting;
