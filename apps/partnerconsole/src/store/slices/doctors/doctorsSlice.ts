import type { DoctorList } from "@/libs/utils/doctorsUtils/model";
import { createSlice } from "@reduxjs/toolkit";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindDoctorsState } from "./doctorsThunks";

export type DoctorsState = {
  list: AsyncState<DoctorList>;
  save: AsyncState<null>;
};

const initialState: DoctorsState = {
  list: idle(),
  save: idle(),
};

const slice = createSlice({
  name: "doctors",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindDoctorsState(builder),
});

export const doctorsReducer = slice.reducer;
