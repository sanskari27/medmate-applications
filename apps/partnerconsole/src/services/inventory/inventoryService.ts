import type { InventoryList, InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { request, withQuery } from "@/services/http";

export type InventoryQuery = { page?: number; size?: number; q?: string; filter?: string };

export function listInventory(args?: InventoryQuery) {
  return request<InventoryList>(
    withQuery("/pharmacy/inventory", {
      page: args?.page ?? 1,
      size: args?.size ?? 25,
      q: args?.q,
      filter: args?.filter,
    }),
  );
}

export function setInventoryLocation(productId: string, body: { rack?: string; rackAlt?: string }) {
  return request<{ product: InventoryProduct }>(
    `/pharmacy/inventory/${encodeURIComponent(productId)}/location`,
    { method: "PATCH", body },
  );
}

export function setSellLoose(productId: string, sellLoose: boolean) {
  return request<{ product: InventoryProduct }>(
    `/pharmacy/inventory/${encodeURIComponent(productId)}/sell-loose`,
    { method: "PUT", body: { sellLoose } },
  );
}

export function setOnlineSellable(productId: string, onlineSellable: boolean) {
  return request<{ product: InventoryProduct }>(
    `/pharmacy/inventory/${encodeURIComponent(productId)}/online-sellable`,
    { method: "PUT", body: { onlineSellable } },
  );
}

export function setHsn(productId: string, hsn: string) {
  return request<{ product: InventoryProduct }>(
    `/pharmacy/inventory/${encodeURIComponent(productId)}/hsn`,
    { method: "PUT", body: { hsn } },
  );
}

export function setReorderLevel(productId: string, reorderLevel: number) {
  return request<{ product: InventoryProduct }>(
    `/pharmacy/inventory/${encodeURIComponent(productId)}`,
    { method: "PATCH", body: { reorderLevel } },
  );
}

export function setOnlinePrice(productId: string, onlineMrp: string, onlinePrice: string) {
  return request<{ product: InventoryProduct }>(
    `/pharmacy/inventory/${encodeURIComponent(productId)}/online-price`,
    { method: "PUT", body: { onlineMrp, onlinePrice } },
  );
}

export function clearOnlinePrice(productId: string) {
  return request<{ product: InventoryProduct }>(
    `/pharmacy/inventory/${encodeURIComponent(productId)}/online-price`,
    { method: "DELETE" },
  );
}
