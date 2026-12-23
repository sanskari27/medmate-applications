import type { RiderCashState } from "./riderCashTypes";

type Tree = { riderCash: RiderCashState };

export const selectCashHeld = (state: Tree) => state.riderCash.held;
export const selectCashouts = (state: Tree) => state.riderCash.cashouts;
export const selectCashDeposit = (state: Tree) => state.riderCash.deposit;
export const selectCashoutDecision = (state: Tree) => state.riderCash.decision;
