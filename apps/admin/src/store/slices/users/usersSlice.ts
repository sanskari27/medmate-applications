import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { usersInitialState } from "./usersTypes";
import { fetchPerson, fetchStaff } from "./usersThunks";

const usersSlice = createSlice({
  name: "users",
  initialState: usersInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchStaff, (state) => state.list, "Could not load staff");
    bindAsync(builder, fetchPerson, (state) => state.person, "Could not open this person");
  },
});

export const usersReducer = usersSlice.reducer;
