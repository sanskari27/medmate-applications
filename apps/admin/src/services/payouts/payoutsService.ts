import { request } from "@/services/api";
import type { PaidPayouts, PayoutFilters, PayoutPage, PayoutQuery } from "@/libs/types/payouts";

export const payoutsService = {
  list(query: PayoutQuery) {
    return request<PayoutPage>("/api/v1/admin/payouts", { params: query });
  },
  exportCsv(filters: PayoutFilters) {
    return request<string>("/api/v1/admin/payouts/export", {
      params: filters,
      responseType: "text",
    });
  },
  pay(ids: string[], reference: string) {
    return request<PaidPayouts>("/api/v1/admin/payouts/paid", {
      method: "POST",
      body: { ids, reference },
    });
  },
};
