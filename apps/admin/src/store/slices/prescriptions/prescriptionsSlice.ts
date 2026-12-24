import { createSlice } from "@reduxjs/toolkit";
import { showRecord } from "@/libs/types/asyncState";
import { bindAsync } from "@/store/bindAsync";
import { prescriptionsInitialState } from "./prescriptionsTypes";
import { decidePrescription, fetchPrescription, fetchPrescriptions } from "./prescriptionsThunks";

const slice = createSlice({
  name: "prescriptions",
  initialState: prescriptionsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchPrescriptions, (state) => state.list, "Could not load prescriptions");
    bindAsync(
      builder,
      fetchPrescription,
      (state) => state.detail,
      "Could not load this prescription",
    );
    bindAsync(
      builder,
      decidePrescription,
      (state) => state.decide,
      "Could not approve this prescription",
      {
        fulfilled: (state, detail) => showRecord(state.detail, detail.id, detail),
      },
    );
  },
});
export const prescriptionsReducer = slice.reducer;
