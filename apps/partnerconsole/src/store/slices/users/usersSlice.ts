import type { StaffMember } from "@/libs/utils/usersUtils/catalog";
import { createSlice } from "@reduxjs/toolkit";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindUsersState } from "./usersThunks";

export type UsersState = {
  list: AsyncState<StaffMember[]>;
  save: AsyncState<null>;
};

const initialState: UsersState = {
  list: idle(),
  save: idle(),
};

const slice = createSlice({
  name: "users",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindUsersState(builder),
});

export const usersReducer = slice.reducer;
