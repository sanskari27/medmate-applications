import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { medicineRequestsInitialState } from "./medicineRequestsTypes";
import { decideMedicineRequest, fetchMedicineRequests } from "./medicineRequestsThunks";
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
