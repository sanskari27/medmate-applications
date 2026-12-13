import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { prescriptionsInitialState } from "./prescriptionsTypes";
import { decidePrescription, fetchPrescriptions } from "./prescriptionsThunks";

const slice = createSlice({
  name: "prescriptions",
  initialState: prescriptionsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchPrescriptions, (state) => state.list, "Could not load prescriptions", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(
      builder,
      decidePrescription,
      (state) => state.decide,
      "Could not approve this prescription",
      {
        fulfilled: (state, detail) => {
          state.detail.data = detail;
          state.detail.status = "succeeded";
          state.detail.error = null;
        },
      },
    );
  },
});
export const prescriptionsReducer = slice.reducer;
