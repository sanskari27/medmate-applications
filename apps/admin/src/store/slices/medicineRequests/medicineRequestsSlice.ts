import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { medicineRequestsInitialState } from "./medicineRequestsTypes";
import {
  decideMedicineRequest,
  fetchMedicineRequest,
  fetchMedicineRequests,
  searchRequestMedicines,
} from "./medicineRequestsThunks";
const slice = createSlice({
  name: "medicineRequests",
  initialState: medicineRequestsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchMedicineRequests, (state) => state.list, "Could not load requests", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(
      builder,
      fetchMedicineRequest,
      (state) => state.detail,
      "Could not load this request",
    );
    bindAsync(
      builder,
      searchRequestMedicines,
      (state) => state.medicines,
      "Could not search medicines",
    );
    bindAsync(
      builder,
      decideMedicineRequest,
      (state) => state.decide,
      "Could not complete this request",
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
export const medicineRequestsReducer = slice.reducer;
