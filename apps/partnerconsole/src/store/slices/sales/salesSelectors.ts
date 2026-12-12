import { createSelector } from "@reduxjs/toolkit";
import type { SalesState } from "./salesSlice";

export const selectSales = (state: { sales: SalesState }) => state.sales.list;
export const selectSaleRows = createSelector(selectSales, (list) => list.data?.sales);
export const selectSaleDetail = (state: { sales: SalesState }) => state.sales.detail;
export const selectSaleSave = (state: { sales: SalesState }) => state.sales.save;
