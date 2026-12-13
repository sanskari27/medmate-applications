import type { SaleList, SaleOne, SaleReturnBody } from "@/libs/utils/salesUtils/model";
import { request } from "@/services/http";

export function listSales() {
  return request<SaleList>("/pharmacy/bills");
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
