import { createSlice } from "@reduxjs/toolkit";
import type { AdmissionList, WardList } from "@/libs/utils/wardsUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindWards } from "./wardsThunks";
export type WardsState = {
  wards: AsyncState<WardList>;
  admissions: AsyncState<AdmissionList>;
  save: AsyncState<null>;
};
const initialState: WardsState = { wards: idle(), admissions: idle(), save: idle() };
const slice = createSlice({
  name: "wards",
  initialState,
  reducers: {},
  extraReducers: (b) => bindWards(b),
});
export const wardsReducer = slice.reducer;
