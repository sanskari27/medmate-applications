import { createSlice } from "@reduxjs/toolkit";
import type { DistributorList, PaymentList } from "@/libs/utils/distributorsUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindDistributors } from "./distributorsThunks";

export type PaymentQuery = { code: string; page: number; size: number; from?: string; to?: string };
export type DistributorsState = {
  list: AsyncState<DistributorList>;
  statement: AsyncState<PaymentList>;
  ledger: AsyncState<PaymentList>;
  statementQuery: PaymentQuery | null;
  ledgerQuery: PaymentQuery | null;
  save: AsyncState<null>;
  payment: AsyncState<null>;
};
const initialState: DistributorsState = {
  list: idle(),
  statement: idle(),
  ledger: idle(),
  statementQuery: null,
  ledgerQuery: null,
  save: idle(),
  payment: idle(),
};
const slice = createSlice({
  name: "distributors",
  initialState,
  reducers: {},
  extraReducers: (b) => bindDistributors(b),
});
export const distributorsReducer = slice.reducer;
