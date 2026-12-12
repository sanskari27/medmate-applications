import { createSlice } from "@reduxjs/toolkit";
import type { CasePage, Faq, SupportCase } from "@/libs/utils/supportUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindSupport } from "./supportThunks";
export type SupportState = {
  faqs: AsyncState<Faq[]>;
  cases: AsyncState<CasePage>;
  detail: AsyncState<SupportCase>;
  casesQuery: { page: number; size: number } | null;
  openId: string | null;
  save: AsyncState<null>;
};
const initialState: SupportState = {
  faqs: idle(),
  cases: idle(),
  detail: idle(),
  casesQuery: null,
  openId: null,
  save: idle(),
};
const slice = createSlice({
  name: "support",
  initialState,
  reducers: {},
  extraReducers: (b) => bindSupport(b),
});
export const supportReducer = slice.reducer;
