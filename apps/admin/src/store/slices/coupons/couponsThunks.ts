import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import { couponsService } from "@/services/coupons";
import { pharmaciesService } from "@/services/pharmacies";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectCoupon } from "./couponsSelectors";
import type { CouponsState } from "./couponsTypes";

export const fetchCoupons = loadThunk(
  "coupons/fetchList",
  (query: { page: number; size: number }) => couponsService.list(query),
  "Could not load coupons",
);
export const fetchCoupon = loadThunk(
  "coupons/fetchOne",
  (id: string) => couponsService.read(id),
  "Could not load this coupon",
);
export const searchCouponPharmacies = loadThunk(
  "coupons/searchPharmacies",
  (query: { page: number; size: number }) => pharmaciesService.listOwners(query),
  "Could not load pharmacies",
);
export const saveCoupon = createAsyncThunk(
  "coupons/save",
  async (arg: { id?: string; body: FormData }, api) => {
    try {
      const saved = await couponsService.save(arg.body, arg.id);
      const args = (api.getState() as { coupons: CouponsState }).coupons.listArgs;
      if (args) await api.dispatch(fetchCoupons(args));
      if (arg.id) await api.dispatch(reloadRecord(fetchCoupon, selectCoupon, arg.id));
      return saved;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this coupon"));
    }
  },
);
