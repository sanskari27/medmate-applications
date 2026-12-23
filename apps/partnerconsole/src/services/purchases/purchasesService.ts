import type {
  MedicineHit,
  MedicineSnapshot,
  PurchaseList,
  PurchaseOne,
} from "@/libs/utils/purchasesUtils/model";
import { request, withQuery } from "@/services/http";

export type PurchaseQuery = {
  productId?: string;
  q?: string;
  from?: string;
  to?: string;
  distributorId?: string;
  page: number;
  size: number;
};

export function listPurchases(query: PurchaseQuery) {
  return request<PurchaseList>(
    withQuery("/pharmacy/purchases", {
      page: query.page,
      size: query.size,
      productId: query.productId,
      q: query.q,
      from: query.from,
      to: query.to,
      distributorId: query.distributorId,
    }),
  );
}

export function readPurchase(id: string) {
  return request<PurchaseOne>(`/pharmacy/purchases/${encodeURIComponent(id)}`);
}

export function createPurchase(body: unknown) {
  return request<PurchaseOne>("/pharmacy/purchases", { method: "POST", body });
}

export function createPurchaseReturn(id: string, body: unknown, key: string) {
  return request<PurchaseOne>(`/pharmacy/purchases/${id}/returns`, {
    method: "POST",
    body,
    headers: { "Idempotency-Key": key },
  });
}

export function searchMedicines(q: string, signal?: AbortSignal) {
  return request<{ medicines: MedicineHit[] }>(
    `/pharmacy/medicines/search?q=${encodeURIComponent(q)}`,
    { signal },
  );
}

export function validateMedicines(ids: string[]) {
  return request<{ products: MedicineSnapshot[]; missing: string[]; ambiguous: string[] }>(
    "/pharmacy/medicines/validate",
    { method: "POST", body: { ids } },
  );
}
