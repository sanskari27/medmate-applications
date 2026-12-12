import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { couponsInitialState } from "./couponsTypes";
import { fetchCoupon, fetchCoupons, saveCoupon, searchCouponPharmacies } from "./couponsThunks";
const slice = createSlice({
  name: "coupons",
  initialState: couponsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchCoupons, (state) => state.list, "Could not load coupons", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(builder, fetchCoupon, (state) => state.detail, "Could not load this coupon");
    bindAsync(builder, saveCoupon, (state) => state.save, "Could not save this coupon");
    bindAsync(
      builder,
      searchCouponPharmacies,
      (state) => state.pharmacySearch,
      "Could not load pharmacies",
    );
  },
});
export const couponsReducer = slice.reducer;
