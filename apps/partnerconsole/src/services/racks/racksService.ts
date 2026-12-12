import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { request } from "@/services/http";

export type RackList = { racks: string[]; products: InventoryProduct[] };

export function listRacks() {
  return request<RackList>("/pharmacy/racks");
}

export function createRack(rack: string) {
  return request<RackList>("/pharmacy/racks", { method: "POST", body: { rack } });
}

export function bulkAssignLocations(ids: string[], rack: string) {
  return request<RackList>("/pharmacy/inventory/location/bulk", {
    method: "POST",
    body: { ids, rack },
  });
}
