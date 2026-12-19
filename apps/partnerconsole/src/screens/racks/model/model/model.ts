import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";

export type RackAccess = {
  create: boolean;
  update: boolean;
  export: boolean;
};

export type RackGroup = {
  code: string;
  zone: string;
  items: InventoryProduct[];
};

export function canOpenRacks(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("racks:read");
}

export function racksAccess(
  role: string | null | undefined,
  permissions: string[] | undefined,
): RackAccess {
  const owner = role === "owner";
  const keys = permissions ?? [];
  return {
    create: owner || keys.includes("racks:create"),
    update: owner || keys.includes("racks:update"),
    export: owner || keys.includes("racks:export"),
  };
}

export function normalizeRack(code: string | null | undefined) {
  return (code ?? "").trim().toUpperCase();
}

export function composeRack(rack: string, shelf: string, bin: string) {
  const letter = rack.trim().toUpperCase();
  const shelfCode = shelf.trim();
  const binCode = bin.trim();
  if (!letter) return "";
  return `${letter}${shelfCode}${binCode ? `-${binCode}` : ""}`;
}

export function rackZone(code: string) {
  const trimmed = code.trim();
  const leadingLetters = trimmed.match(/^[A-Za-z]+/);
  const leadingToken = leadingLetters ?? trimmed.match(/^[^\s\-_/.]+/);
  return (leadingToken ? leadingToken[0] : trimmed).toUpperCase();
}

export function locationCodes(product: Pick<InventoryProduct, "rack" | "rackAlt">) {
  return [product.rack, product.rackAlt].map((code) => (code ?? "").trim()).filter(Boolean);
}

export function hasLocation(product: Pick<InventoryProduct, "rack">) {
  return Boolean(product.rack && product.rack.trim());
}

export function units(product: InventoryProduct) {
  return product.batches.reduce((sum, batch) => sum + batch.qty, 0);
}

export function unassignedProducts(products: InventoryProduct[]) {
  return products.filter((product) => !hasLocation(product));
}

export function groupByLocation(products: InventoryProduct[], registry: string[]): RackGroup[] {
  const medicinesByCode = new Map<string, InventoryProduct[]>();
  for (const saved of registry) {
    const code = normalizeRack(saved);
    if (code && !medicinesByCode.has(code)) medicinesByCode.set(code, []);
  }
  for (const product of products) {
    const code = normalizeRack(product.rack);
    if (!code) continue;
    const medicines = medicinesByCode.get(code) ?? [];
    medicines.push(product);
    medicinesByCode.set(code, medicines);
  }
  return [...medicinesByCode.entries()]
    .map(([code, items]) => ({ code, zone: rackZone(code), items }))
    .sort((left, right) =>
      left.code.localeCompare(right.code, undefined, { numeric: true, sensitivity: "base" }),
    );
}

export function matchesRack(product: InventoryProduct, term: string) {
  const text = term.trim().toLowerCase();
  if (!text) return true;
  const haystack =
    `${product.name} ${product.composition ?? ""} ${product.marketer ?? ""}`.toLowerCase();
  return (
    haystack.includes(text) ||
    locationCodes(product).some((code) => code.toLowerCase().includes(text))
  );
}
