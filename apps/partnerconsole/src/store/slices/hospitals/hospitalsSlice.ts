import { createSlice } from "@reduxjs/toolkit";
import type { HospitalDetail, HospitalList } from "@/libs/utils/hospitalsUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindHospitals } from "./hospitalsThunks";

export type HospitalsState = {
  list: AsyncState<HospitalList>;
  detail: AsyncState<HospitalDetail>;
  save: AsyncState<null>;
  query: string;
};

const initialState: HospitalsState = {
  list: idle(),
  detail: idle(),
  save: idle(),
  query: "",
};

const slice = createSlice({
  name: "hospitals",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindHospitals(builder),
});

export const hospitalsReducer = slice.reducer;
