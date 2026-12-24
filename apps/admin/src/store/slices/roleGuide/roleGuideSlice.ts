import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { fetchRoleGuide } from "./roleGuideThunks";
import { roleGuideInitialState } from "./roleGuideTypes";

const roleGuideSlice = createSlice({
  name: "roleGuide",
  initialState: roleGuideInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchRoleGuide, (state) => state.guide, "Could not load the role guide");
  },
});

export const roleGuideReducer = roleGuideSlice.reducer;
