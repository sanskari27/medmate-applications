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
import type { DoctorList, DoctorPayload } from "@/libs/utils/doctorsUtils/model";
import * as api from "@/services/doctors";
import type { DoctorsState } from "./doctorsSlice";

export const loadDoctors = createAsyncThunk<DoctorList, void, { rejectValue: string }>(
  "doctors/loadDoctors",
  (_arg, thunkApi) =>
    attempt(() => api.listDoctors(), "Could not load doctors", thunkApi.rejectWithValue),
);

export const createDoctor = createAsyncThunk<
  DoctorList | null,
  DoctorPayload | FormData,
  { rejectValue: string }
>("doctors/createDoctor", (body, thunkApi) =>
  writeThen(
    () => api.createDoctor(body),
    () => api.listDoctors(),
    "Could not save this doctor",
    thunkApi.rejectWithValue,
  ),
);

export const updateDoctor = createAsyncThunk<
  DoctorList | null,
  { id: string; body: DoctorPayload | FormData },
  { rejectValue: string }
>("doctors/updateDoctor", (input, thunkApi) =>
  writeThen(
    () => api.updateDoctor(input.id, input.body),
    () => api.listDoctors(),
    "Could not save this doctor",
    thunkApi.rejectWithValue,
  ),
);

export function bindDoctorsState(builder: ActionReducerMapBuilder<DoctorsState>) {
  builder
    .addCase(loadDoctors.pending, (state) => {
      beginList(state.list);
    })
    .addCase(loadDoctors.fulfilled, (state, action) => {
      succeed(state.list, action.payload);
    })
    .addCase(loadDoctors.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load doctors"));
    })
    .addCase(createDoctor.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(createDoctor.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createDoctor.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this doctor"));
    })
    .addCase(updateDoctor.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(updateDoctor.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(updateDoctor.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this doctor"));
    });
}
