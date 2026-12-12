import { createSlice } from "@reduxjs/toolkit";
import type { SaleList, SaleOne } from "@/libs/utils/salesUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { SaleQuery } from "@/services/sales";
import { bindSales } from "./salesThunks";

export type SalesState = {
  list: AsyncState<SaleList>;
  detail: AsyncState<SaleOne>;
  query: SaleQuery | null;
  detailId: string | null;
  save: AsyncState<null>;
};

const initialState: SalesState = {
  list: idle(),
  detail: idle(),
  query: null,
  detailId: null,
  save: idle(),
};

const slice = createSlice({
  name: "sales",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindSales(builder),
});

export const salesReducer = slice.reducer;
