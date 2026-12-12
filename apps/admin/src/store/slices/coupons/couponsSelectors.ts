import type { CouponsState } from "./couponsTypes";
type Tree = { coupons: CouponsState };
export const selectCoupons = (state: Tree) => state.coupons.list;
export const selectCoupon = (state: Tree) => state.coupons.detail;
export const selectCouponSave = (state: Tree) => state.coupons.save;
export const selectCouponPharmacies = (state: Tree) => state.coupons.pharmacySearch;
