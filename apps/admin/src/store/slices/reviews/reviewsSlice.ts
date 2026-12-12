import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { reviewsInitialState } from "./reviewsTypes";
import { decideApplication, fetchApplication, fetchApplications } from "./reviewsThunks";

const reviewsSlice = createSlice({
  name: "reviews",
  initialState: reviewsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchApplications, (state) => state.list, "Could not load applications", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(
      builder,
      fetchApplication,
      (state) => state.detail,
      "Could not open this application",
    );
    bindAsync(builder, decideApplication, (state) => state.decide, "Could not save this decision");
  },
});

export const reviewsReducer = reviewsSlice.reducer;
