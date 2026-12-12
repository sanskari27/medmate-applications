import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { usersInitialState } from "./usersTypes";
import { createStaff, fetchStaff, updateStaff } from "./usersThunks";

const usersSlice = createSlice({
  name: "users",
  initialState: usersInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchStaff, (state) => state.list, "Could not load staff");
    bindAsync(builder, createStaff, (state) => state.create, "Could not save this user", {
      fulfilled: (state, member) => {
        const rows = state.list.data ?? [];
        state.list.data = [member, ...rows.filter((row) => row.id !== member.id)];
        state.list.status = "succeeded";
        state.list.error = null;
      },
    });
    bindAsync(builder, updateStaff, (state) => state.update, "Could not update this user", {
      fulfilled: (state, member) => {
        if (!state.list.data) state.list.data = [member];
        else state.list.data = state.list.data.map((row) => (row.id === member.id ? member : row));
        state.list.status = "succeeded";
        state.list.error = null;
      },
    });
  },
});

export const usersReducer = usersSlice.reducer;
