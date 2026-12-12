import type { DistributorsState } from "./distributorsSlice";
export const selectDistributors = (state: { distributors: DistributorsState }) =>
  state.distributors.list;
export const selectStatement = (state: { distributors: DistributorsState }) =>
  state.distributors.statement;
export const selectLedger = (state: { distributors: DistributorsState }) =>
  state.distributors.ledger;
export const selectDistributorSave = (state: { distributors: DistributorsState }) =>
  state.distributors.save;
export const selectDistributorPayment = (state: { distributors: DistributorsState }) =>
  state.distributors.payment;
