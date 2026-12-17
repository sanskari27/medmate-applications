import type { SaleList, SaleOne, SaleReturnBody } from "@/libs/utils/salesUtils/model";
import { request, withQuery } from "@/services/http";

export type SaleQuery = {
  q?: string;
  from?: string;
  to?: string;
  channel?: string;
  page: number;
  size: number;
};

export function listSales(query: SaleQuery = { page: 1, size: 25 }) {
  return request<SaleList>(
    withQuery("/pharmacy/bills", {
      page: query.page,
      size: query.size,
      q: query.q,
      from: query.from,
      to: query.to,
      channel: query.channel,
    }),
  );
}

export function readSale(number: string) {
  return request<SaleOne>(`/pharmacy/bills/${encodeURIComponent(number)}`);
}

export function createSaleReturn(number: string, body: unknown) {
  return request<SaleReturnBody>(`/pharmacy/bills/${encodeURIComponent(number)}/returns`, {
    method: "POST",
    body,
  });
}
