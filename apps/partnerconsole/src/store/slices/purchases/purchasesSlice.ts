import { createSlice } from "@reduxjs/toolkit";
import type { PurchaseList, PurchaseOne } from "@/libs/utils/purchasesUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { PurchaseQuery } from "@/services/purchases";
import { bindPurchases } from "./purchasesThunks";

export type PurchasesState = {
  list: AsyncState<PurchaseList>;
  detail: AsyncState<PurchaseOne>;
  query: PurchaseQuery | null;
  detailId: string | null;
  save: AsyncState<null>;
};

const initialState: PurchasesState = {
  list: idle(),
  detail: idle(),
  query: null,
  detailId: null,
  save: idle(),
};

const slice = createSlice({
  name: "purchases",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindPurchases(builder),
});

export const purchasesReducer = slice.reducer;
