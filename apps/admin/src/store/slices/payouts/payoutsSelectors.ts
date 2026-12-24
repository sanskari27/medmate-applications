import type { PayoutsState } from "./payoutsTypes";

type Tree = { payouts: PayoutsState };

export const selectDue = (state: Tree) => state.payouts.due;
export const selectPayments = (state: Tree) => state.payouts.payments;
export const selectPayment = (state: Tree) => state.payouts.payment;
export const selectShop = (state: Tree) => state.payouts.shop;
export const selectShopOrders = (state: Tree) => state.payouts.orders;
export const selectOrderPayout = (state: Tree) => state.payouts.order;
export const selectStatement = (state: Tree) => state.payouts.statement;
