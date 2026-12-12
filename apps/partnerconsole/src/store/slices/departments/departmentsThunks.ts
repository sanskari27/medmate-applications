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
import type { DepartmentList, DepartmentPayload } from "@/libs/utils/departmentsUtils/model";
import * as api from "@/services/departments";
import type { DepartmentsState } from "./departmentsSlice";

export const loadDepartments = createAsyncThunk<DepartmentList, void, { rejectValue: string }>(
  "departments/loadDepartments",
  (_arg, thunkApi) =>
    attempt(() => api.listDepartments(), "Could not load departments", thunkApi.rejectWithValue),
);

export const createDepartment = createAsyncThunk<
  DepartmentList | null,
  DepartmentPayload,
  { rejectValue: string }
>("departments/createDepartment", (body, thunkApi) =>
  writeThen(
    () => api.createDepartment(body),
    () => api.listDepartments(),
    "Could not save this department",
    thunkApi.rejectWithValue,
  ),
);

export const updateDepartment = createAsyncThunk<
  DepartmentList | null,
  { id: string; body: DepartmentPayload },
  { rejectValue: string }
>("departments/updateDepartment", (input, thunkApi) =>
  writeThen(
    () => api.updateDepartment(input.id, input.body),
    () => api.listDepartments(),
    "Could not save this department",
    thunkApi.rejectWithValue,
  ),
);

export function bindDepartmentsState(builder: ActionReducerMapBuilder<DepartmentsState>) {
  builder
    .addCase(loadDepartments.pending, (state) => {
      beginList(state.list);
    })
    .addCase(loadDepartments.fulfilled, (state, action) => {
      succeed(state.list, action.payload);
    })
    .addCase(loadDepartments.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load departments"));
    })
    .addCase(createDepartment.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(createDepartment.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createDepartment.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this department"));
    })
    .addCase(updateDepartment.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(updateDepartment.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(updateDepartment.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this department"));
    });
}
