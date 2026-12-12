import type { SaleList, SaleOne } from "@/libs/utils/salesUtils/model";
import { request, withQuery } from "@/services/http";

export type SaleQuery = {
  page: number;
  size: number;
  q?: string;
  from?: string;
  to?: string;
  type?: string;
  channel?: string;
};

export function listSales(query: SaleQuery) {
  return request<SaleList>(
    withQuery("/pharmacy/sales", {
      page: query.page,
      size: query.size,
      q: query.q,
      from: query.from,
      to: query.to,
      type: query.type,
      channel: query.channel,
    }),
  );
}

export function readSale(id: string) {
  return request<SaleOne>(`/pharmacy/sales/${encodeURIComponent(id)}`);
}

export function createSaleReturn(id: string, body: unknown) {
  return request<SaleOne>(`/pharmacy/sales/${encodeURIComponent(id)}/returns`, {
    method: "POST",
    body,
  });
}
