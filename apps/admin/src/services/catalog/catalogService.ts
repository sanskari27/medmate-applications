import { request } from "@/services/api";
import type { CatalogKind, CatalogList, ProductsResponse } from "@/libs/utils/catalog/model";
import type { CatalogQuery } from "./catalogTypes";

function paramsOf(query: CatalogQuery): Record<string, string | number> {
  const params: Record<string, string | number> = { page: query.page, size: query.size };
  if (query.kind) params.kind = query.kind;
  const q = query.q.trim();
  if (q) params.q = q;
  if (query.displayName) params.displayName = query.displayName;
  if (query.prescription) params.prescription = query.prescription;
  const form = query.form.trim();
  if (form) params.form = form;
  const medicineType = query.medicineType.trim();
  if (medicineType) params.medicineType = medicineType;
  const fmcgType = query.fmcgType.trim();
  if (fmcgType) params.fmcgType = fmcgType;
  const marketer = query.marketer.trim();
  if (marketer) params.marketer = marketer;
  return params;
}

export const catalogService = {
  list(query: CatalogQuery) {
    return request<CatalogList>("/api/v1/catalog", { params: paramsOf(query) });
  },
  readProduct(productId: string) {
    return request<ProductsResponse>(`/api/products/${encodeURIComponent(productId)}`);
  },
  saveProduct(kind: CatalogKind, body: Record<string, unknown>, productId?: string) {
    const collection = kind === "drug" ? "drugs" : "fmcg";
    const url = productId
      ? `/api/v1/catalog/${collection}/${encodeURIComponent(productId)}`
      : `/api/v1/catalog/${collection}`;
    return request<ProductsResponse>(url, { method: productId ? "PUT" : "POST", body });
  },
};
