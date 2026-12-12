import { createSlice } from "@reduxjs/toolkit";
import type { PatientDetail, PatientList } from "@/libs/utils/patientsUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { PatientQuery } from "@/services/patients";
import { bindPatients } from "./patientsThunks";

export type PatientsState = {
  list: AsyncState<PatientList>;
  detail: AsyncState<{ patient: PatientDetail }>;
  query: PatientQuery | null;
  phone: string | null;
  save: AsyncState<null>;
  exporting: AsyncState<null>;
};

const initialState: PatientsState = {
  list: idle(),
  detail: idle(),
  query: null,
  phone: null,
  save: idle(),
  exporting: idle(),
};

const slice = createSlice({
  name: "patients",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindPatients(builder),
});

export const patientsReducer = slice.reducer;
