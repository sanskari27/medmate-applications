import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import { usersService, type CreateStaffBody, type UpdateStaffBody } from "@/services/users";

export const fetchStaff = createAsyncThunk("users/fetchStaff", async (_, { rejectWithValue }) => {
  try {
    return await usersService.list();
  } catch (error) {
    return rejectWithValue(problemMessage(error, "Could not load staff"));
  }
});

export const createStaff = createAsyncThunk(
  "users/createStaff",
  async (body: CreateStaffBody, { rejectWithValue }) => {
    try {
      return await usersService.create(body);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not save this user"));
    }
  },
);

export const updateStaff = createAsyncThunk(
  "users/updateStaff",
  async (arg: { id: string; body: UpdateStaffBody }, { rejectWithValue }) => {
    try {
      return await usersService.update(arg.id, arg.body);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not update this user"));
    }
  },
);
