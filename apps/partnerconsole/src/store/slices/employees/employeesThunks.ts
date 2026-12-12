import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { attempt, writeThen } from "@/store/attempt";
import type { EmployeeList, EmployeePayload } from "@/libs/utils/employeesUtils/model";
import * as api from "@/services/employees";
import type { EmployeesState } from "./employeesSlice";

export const loadEmployees = createAsyncThunk<EmployeeList, void, { rejectValue: string }>(
  "employees/loadEmployees",
  (_arg, thunkApi) =>
    attempt(() => api.listEmployees(), "Could not load employees", thunkApi.rejectWithValue),
);

export const createEmployee = createAsyncThunk<
  EmployeeList | null,
  EmployeePayload | FormData,
  { rejectValue: string }
>("employees/createEmployee", (body, thunkApi) =>
  writeThen(
    () => api.createEmployee(body),
    () => api.listEmployees(),
    "Could not save this employee",
    thunkApi.rejectWithValue,
  ),
);

export const updateEmployee = createAsyncThunk<
  EmployeeList | null,
  { code: string; body: EmployeePayload | FormData | { status: "inactive" } },
  { rejectValue: string }
>("employees/updateEmployee", (input, thunkApi) =>
  writeThen(
    () => api.updateEmployee(input.code, input.body),
    () => api.listEmployees(),
    "Could not save this employee",
    thunkApi.rejectWithValue,
  ),
);

export const loadEmployeeImage = createAsyncThunk<Blob, string, { rejectValue: string }>(
  "employees/image",
  (path, thunkApi) =>
    attempt(
      () => api.readEmployeeImage(path, thunkApi.signal),
      "Could not load the photo",
      thunkApi.rejectWithValue,
    ),
);

export function bindEmployeesState(builder: ActionReducerMapBuilder<EmployeesState>) {
  builder
    .addCase(loadEmployees.pending, (state) => {
      beginList(state.list);
    })
    .addCase(loadEmployees.fulfilled, (state, action) => {
      succeed(state.list, action.payload);
    })
    .addCase(loadEmployees.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load employees"));
    })
    .addCase(createEmployee.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(createEmployee.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createEmployee.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this employee"));
    })
    .addCase(updateEmployee.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(updateEmployee.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(updateEmployee.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this employee"));
    });
}
