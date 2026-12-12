import { request } from "@/services/api";
import type { CouponDetail, CouponList } from "@/libs/utils/coupons/model";

export const couponsService = {
  list(query: { page: number; size: number }) {
    return request<CouponList>("/api/v1/coupons", { params: query });
  },
  read(id: string) {
    return request<{ coupon: CouponDetail }>(`/api/v1/coupons/${id}`);
  },
  save(body: FormData, id?: string) {
    return request<{ coupon: CouponDetail }>(id ? `/api/v1/coupons/${id}` : "/api/v1/coupons", {
      method: id ? "PUT" : "POST",
      body,
    });
  },
};
