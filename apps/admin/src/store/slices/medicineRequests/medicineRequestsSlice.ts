import { createSlice } from "@reduxjs/toolkit";
import { showRecord } from "@/libs/types/asyncState";
import { bindAsync } from "@/store/bindAsync";
import { medicineRequestsInitialState } from "./medicineRequestsTypes";
import {
  decideMedicineRequest,
  fetchMedicineRequest,
  fetchMedicineRequests,
} from "./medicineRequestsThunks";
const slice = createSlice({
  name: "medicineRequests",
  initialState: medicineRequestsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchMedicineRequests, (state) => state.list, "Could not load requests");
    bindAsync(
      builder,
      fetchMedicineRequest,
      (state) => state.detail,
      "Could not load this request",
    );
    bindAsync(
      builder,
      decideMedicineRequest,
      (state) => state.decide,
      "Could not complete this request",
      {
        fulfilled: (state, detail) => showRecord(state.detail, detail.id, detail),
      },
    );
  },
});
export const medicineRequestsReducer = slice.reducer;
