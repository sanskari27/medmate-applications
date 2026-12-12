import type { RidersState } from "./ridersTypes";
type Tree = { riders: RidersState };
export const selectRiders = (state: Tree) => state.riders.list;
export const selectRider = (state: Tree) => state.riders.detail;
export const selectRiderReview = (state: Tree) => state.riders.review;
export const selectWorkRates = (state: Tree) => state.riders.rates;
export const selectSaveWorkRates = (state: Tree) => state.riders.saveRates;
