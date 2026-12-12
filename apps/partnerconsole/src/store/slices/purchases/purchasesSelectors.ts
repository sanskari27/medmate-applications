import { createSelector } from "@reduxjs/toolkit";
import type { PurchasesState } from "./purchasesSlice";

export const selectPurchases = (state: { purchases: PurchasesState }) => state.purchases.list;
export const selectPurchaseRows = createSelector(selectPurchases, (list) => list.data?.purchases);
export const selectPurchaseDetail = (state: { purchases: PurchasesState }) =>
  state.purchases.detail;
export const selectPurchaseSave = (state: { purchases: PurchasesState }) => state.purchases.save;
