import type { DepartmentList } from "@/libs/utils/departmentsUtils/model";
import { createSlice } from "@reduxjs/toolkit";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindDepartmentsState } from "./departmentsThunks";

export type DepartmentsState = {
  list: AsyncState<DepartmentList>;
  save: AsyncState<null>;
};

const initialState: DepartmentsState = {
  list: idle(),
  save: idle(),
};

const slice = createSlice({
  name: "departments",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindDepartmentsState(builder),
});

export const departmentsReducer = slice.reducer;
