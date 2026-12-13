import { createSlice } from "@reduxjs/toolkit";
import type { SaleList, SaleOne } from "@/libs/utils/salesUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindSales } from "./salesThunks";

export type SalesState = {
  list: AsyncState<SaleList>;
  detail: AsyncState<SaleOne>;
  detailId: string | null;
  save: AsyncState<null>;
};

const initialState: SalesState = {
  list: idle(),
  detail: idle(),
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
