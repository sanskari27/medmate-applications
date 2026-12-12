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
import type { StaffDraft, StaffMember } from "@/libs/utils/usersUtils/catalog";
import * as api from "@/services/users";
import type { UsersState } from "./usersSlice";

export const loadStaff = createAsyncThunk<StaffMember[], void, { rejectValue: string }>(
  "users/loadStaff",
  (_arg, thunkApi) =>
    attempt(() => api.listStaff(), "Could not load staff", thunkApi.rejectWithValue),
);

export const createStaff = createAsyncThunk<
  StaffMember[] | null,
  StaffDraft,
  { rejectValue: string }
>("users/createStaff", (body, thunkApi) =>
  writeThen(
    () => api.createStaff(body),
    () => api.listStaff(),
    "Could not save this user",
    thunkApi.rejectWithValue,
  ),
);

export const updateStaff = createAsyncThunk<
  StaffMember[] | null,
  { id: string; body: Partial<StaffDraft> & { disabled?: boolean } },
  { rejectValue: string }
>("users/updateStaff", (input, thunkApi) =>
  writeThen(
    () => api.updateStaff(input.id, input.body),
    () => api.listStaff(),
    "Could not save this user",
    thunkApi.rejectWithValue,
  ),
);

export function bindUsersState(builder: ActionReducerMapBuilder<UsersState>) {
  builder
    .addCase(loadStaff.pending, (state) => {
      beginList(state.list);
    })
    .addCase(loadStaff.fulfilled, (state, action) => {
      succeed(state.list, action.payload);
    })
    .addCase(loadStaff.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load staff"));
    })
    .addCase(createStaff.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(createStaff.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createStaff.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this user"));
    })
    .addCase(updateStaff.pending, (state) => {
      beginTask(state.save);
    })
    .addCase(updateStaff.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(updateStaff.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this user"));
    });
}
