import type { SaleList, SaleOne, SaleReturnBody } from "@/libs/utils/salesUtils/model";
import { request, withQuery } from "@/services/http";

export type SaleQuery = {
  page: number;
  size: number;
  q?: string;
  from?: string;
  to?: string;
  channel?: string;
  tender?: string;
  paid?: string;
  type?: string;
  minPayable?: string;
  maxPayable?: string;
  discount?: string;
  rx?: string;
  productId?: string;
};

export function listSales(query: SaleQuery) {
  return request<SaleList>(
    withQuery("/pharmacy/bills", {
      page: query.page,
      size: query.size,
      q: query.q,
      from: query.from,
      to: query.to,
      channel: query.channel,
      tender: query.tender,
      paid: query.paid,
      type: query.type,
      minPayable: query.minPayable,
      maxPayable: query.maxPayable,
      discount: query.discount,
      rx: query.rx,
      productId: query.productId,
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
