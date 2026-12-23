import type { PayoutsState } from "./payoutsTypes";

type Tree = { payouts: PayoutsState };

export const selectPayouts = (state: Tree) => state.payouts.list;
export const selectPayoutShops = (state: Tree) => state.payouts.shops;
export const selectPayoutPay = (state: Tree) => state.payouts.pay;
export const selectPayoutExport = (state: Tree) => state.payouts.csv;
