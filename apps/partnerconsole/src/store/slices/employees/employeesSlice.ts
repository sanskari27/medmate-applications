import type { EmployeeList } from "@/libs/utils/employeesUtils/model";
import { createSlice } from "@reduxjs/toolkit";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindEmployeesState } from "./employeesThunks";

export type EmployeesState = {
  list: AsyncState<EmployeeList>;
  save: AsyncState<null>;
};

const initialState: EmployeesState = {
  list: idle(),
  save: idle(),
};

const slice = createSlice({
  name: "employees",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindEmployeesState(builder),
});

export const employeesReducer = slice.reducer;
