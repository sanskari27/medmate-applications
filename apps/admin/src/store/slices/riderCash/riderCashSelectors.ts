import type { RiderCashState } from "./riderCashTypes";

type Tree = { riderCash: RiderCashState };

export const selectCashHeld = (state: Tree) => state.riderCash.held;
export const selectCashAccount = (state: Tree) => state.riderCash.account;
export const selectRiderStatement = (state: Tree) => state.riderCash.statement;
export const selectCashouts = (state: Tree) => state.riderCash.cashouts;
export const selectCashout = (state: Tree) => state.riderCash.cashout;
