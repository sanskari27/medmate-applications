import type { CouponDetail, CouponList } from "@/libs/utils/coupons/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { OwnerList } from "@/services/pharmacies";
export type CouponsState = {
  list: AsyncState<CouponList>;
  listArgs: { page: number; size: number } | null;
  detail: AsyncState<{ coupon: CouponDetail }>;
  save: AsyncState<{ coupon: CouponDetail }>;
  pharmacySearch: AsyncState<OwnerList>;
};
export const couponsInitialState: CouponsState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  save: idle(),
  pharmacySearch: idle(),
};
