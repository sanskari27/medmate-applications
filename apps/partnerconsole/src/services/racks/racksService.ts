import { request } from "@/services/http";

export type RackProduct = {
  id?: string;
  productId?: string;
  name: string;
  rack: string | null;
};

export type RackPage = {
  racks: string[];
  products?: RackProduct[];
  page: number;
  size: number;
  total: number;
};

export function listRacks() {
  return request<RackPage>("/pharmacy/racks");
}

export function createRack(rack: string) {
  return request<RackPage>("/pharmacy/racks", { method: "POST", body: { rack } });
}

export function bulkAssignLocations(ids: string[], rack: string) {
  return request<RackPage>("/pharmacy/inventory/location/bulk", {
    method: "POST",
    body: { ids, rack },
  });
}
