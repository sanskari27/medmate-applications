import { inr as formatInr } from "@/libs/utils/moneyUtils";

export const inr = formatInr;

export type InventoryAccess = {
  update: boolean;
  export: boolean;
  purchase: boolean;
  adjust: boolean;
};

export type AdjustReason = "opening" | "count" | "damaged" | "expired" | "lost" | "correction";

export const ADJUST_REASONS: { id: AdjustReason; label: string }[] = [
  { id: "opening", label: "Opening stock" },
  { id: "count", label: "Stock count" },
  { id: "damaged", label: "Damaged" },
  { id: "expired", label: "Expired" },
  { id: "lost", label: "Lost" },
  { id: "correction", label: "Correct a batch" },
];

export type StockAdjustment = {
  code: string;
  reason: AdjustReason;
  note: string | null;
  productId: string;
  name: string;
  batchNo: string;
  qtyBefore: number;
  qtyAfter: number;
  looseBefore: number;
  looseAfter: number;
  expiryBefore: string | null;
  expiryAfter: string;
  rateBefore: string | null;
  rateAfter: string;
  mrpBefore: string | null;
  mrpAfter: string;
  gstBefore: number | null;
  gstAfter: number;
  at: string;
};

export type AdjustmentPage = {
  adjustments: StockAdjustment[];
  page: number;
  size: number;
  total: number;
};

export type AdjustmentPayload = {
  reason: AdjustReason;
  note?: string;
  lines: {
    productId: string;
    batchNo: string;
    expiry?: string;
    qty?: number;
    freeQty?: number;
    looseQty?: number;
    rate?: number;
    mrp?: number;
    gst?: number;
  }[];
};

export type InventoryBatch = {
  batchNo: string;
  expiry: string;
  qty: number;
  rate: string;
  mrp: string;
  gst?: number | null;
  looseQty?: number;
  paidQty?: number;
  loosePaid?: boolean;
};

export type InventoryProduct = {
  productId: string;
  name: string;
  marketer: string | null;
  composition: string | null;
  form: string | null;
  pack: string | null;
  type: string | null;
  reorderLevel: number;
  rack: string | null;
  rackAlt: string | null;
  prescriptionRequired?: boolean | null;
  onlineMrp?: string | null;
  onlinePrice?: string | null;
  hsn?: string | null;
  packagingType?: string | null;
  qtyAmount?: string | null;
  qtyUnit?: string | null;
  looselySellable?: boolean;
  sellLoose?: boolean;
  onlineSellable?: boolean;
  unitsPerPack?: number | null;
  batches: InventoryBatch[];
};

export function canSellLoose(product: Pick<InventoryProduct, "looselySellable" | "unitsPerPack">) {
  return product.looselySellable === true && (product.unitsPerPack ?? 0) >= 2;
}

export function quantityLabel(product: Pick<InventoryProduct, "qtyAmount" | "qtyUnit" | "pack">) {
  if (product.qtyAmount) {
    return product.qtyUnit ? `${product.qtyAmount} ${product.qtyUnit}` : product.qtyAmount;
  }
  return product.pack ?? "—";
}

export type InventoryFilter = "all" | "low" | "out" | "expiring" | "expired";

export type InventorySummary = {
  skuCount: number;
  unitCount: number;
  cost: string;
  retail: string;
  lowCount: number;
  outCount: number;
  expiringCount: number;
  expiringCost: string;
};

export type InventoryList = {
  products: InventoryProduct[];
  summary?: InventorySummary;
  page?: number;
  size?: number;
  total?: number;
};

export function canOpenInventory(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("inventory:read");
}

export function inventoryAccess(
  role: string | null | undefined,
  permissions: string[] | undefined,
): InventoryAccess {
  const owner = role === "owner";
  const keys = permissions ?? [];
  return {
    update: owner || keys.includes("inventory:update"),
    export: owner || keys.includes("inventory:export"),
    purchase: owner || (keys.includes("purchases:read") && keys.includes("purchases:create")),
    adjust: owner || keys.includes("inventory:adjust"),
  };
}

export function locationLabel(product: Pick<InventoryProduct, "rack" | "rackAlt">) {
  const codes = [product.rack, product.rackAlt]
    .map((code) => (code ?? "").trim())
    .filter((code) => code.length > 0);
  return codes.length > 0 ? codes.join(" · ") : "—";
}

export function units(product: InventoryProduct): number {
  return product.batches.reduce((sum, batch) => sum + batch.qty + (batch.looseQty ?? 0), 0);
}

export function stockLabel(product: InventoryProduct): string {
  const strips = product.batches.reduce((sum, batch) => sum + batch.qty, 0);
  const tablets = product.batches.reduce((sum, batch) => sum + (batch.looseQty ?? 0), 0);
  return tablets > 0 ? `${strips} + ${tablets}` : String(strips);
}

export function cost(product: InventoryProduct): number {
  return product.batches.reduce((sum, batch) => {
    const paid = batch.paidQty ?? batch.qty;
    const pack = product.unitsPerPack ?? 0;
    const loose =
      batch.loosePaid && pack > 0 ? (Number(batch.rate) * (batch.looseQty ?? 0)) / pack : 0;
    return sum + Number(batch.rate) * paid + loose;
  }, 0);
}

export function retail(product: InventoryProduct): number {
  return product.batches.reduce((sum, batch) => sum + Number(batch.mrp) * batch.qty, 0);
}

export function nearestExpiry(product: InventoryProduct): string | null {
  const dates = product.batches.filter(held).map((batch) => batch.expiry);
  return dates.sort()[0] ?? null;
}

export function isOut(product: InventoryProduct): boolean {
  return product.batches.every((batch) => batch.qty === 0 && (batch.looseQty ?? 0) === 0);
}

export function isLow(product: InventoryProduct): boolean {
  return units(product) > 0 && units(product) <= product.reorderLevel;
}

export function isExpired(product: InventoryProduct, today = new Date()): boolean {
  const current = monthIndex(kolkata(today));
  return product.batches.some((batch) => held(batch) && monthIndex(batch.expiry) < current);
}

export function tableComposition(composition: string | null): string | null {
  if (!composition) return composition;
  return composition.slice(0, 50);
}

export type ExpiryTone = "rose" | "gold" | "gray";

export function expiryTone(expiry: string, today = new Date()): ExpiryTone {
  const index = monthIndex(expiry);
  const current = monthIndex(kolkata(today));
  if (!Number.isFinite(index) || !Number.isFinite(current)) return "gray";
  if (index < current) return "rose";
  if (index <= current + 4) return "gold";
  return "gray";
}

export function expiryLabel(expiry: string, today = new Date()): string {
  const tone = expiryTone(expiry, today);
  if (tone === "rose") return `${expiry} · exp`;
  if (tone === "gold") return `${expiry} · ${monthIndex(expiry) - monthIndex(kolkata(today))}mo`;
  return expiry;
}

export function isExpiring(product: InventoryProduct, today = new Date()): boolean {
  const current = monthIndex(kolkata(today));
  const limit = current + 4;
  return product.batches.some((batch) => {
    const index = monthIndex(batch.expiry);
    return held(batch) && index >= current && index <= limit;
  });
}

export function expiringCost(product: InventoryProduct, today = new Date()): number {
  const current = monthIndex(kolkata(today));
  const limit = current + 4;
  return product.batches
    .filter((batch) => {
      const index = monthIndex(batch.expiry);
      return held(batch) && index >= current && index <= limit;
    })
    .reduce((sum, batch) => sum + Number(batch.rate) * batch.qty, 0);
}

export function matches(
  product: InventoryProduct,
  filter: InventoryFilter,
  query: string,
  today = new Date(),
): boolean {
  const text = query.trim().toLowerCase();
  const batches = product.batches.map((batch) => batch.batchNo).join(" ");
  const haystack =
    `${product.productId} ${product.name} ${product.composition ?? ""} ${product.marketer ?? ""} ${product.rack ?? ""} ${product.rackAlt ?? ""} ${batches}`.toLowerCase();
  if (text && !haystack.includes(text)) return false;
  if (filter === "low") return units(product) <= product.reorderLevel;
  if (filter === "out") return isOut(product);
  if (filter === "expiring") return isExpiring(product, today);
  if (filter === "expired") return isExpired(product, today);
  return true;
}

export function reorderProblem(value: string): string | null {
  if (!/^\d+$/.test(value.trim())) return "Reorder level must be zero or more";
  return null;
}

export function hsnProblem(value: string): string | null {
  const code = value.trim();
  if (!code) return null;
  if (!/^\d{4}$|^\d{6}$|^\d{8}$/.test(code)) {
    return "Enter an HSN of 4, 6, or 8 digits, or leave it blank.";
  }
  return null;
}

export function onlinePriceProblem(onlineMrp: string, onlinePrice: string): string | null {
  const mrp = moneyAmount(onlineMrp);
  const price = moneyAmount(onlinePrice);
  if (mrp == null) return "Enter a valid online MRP in rupees.";
  if (price == null) return "Enter a valid online selling price in rupees.";
  if (price > mrp) return "Online price cannot be higher than online MRP. Enter MRP or less.";
  return null;
}

export function onlineAmounts(onlineMrp: string, onlinePrice: string) {
  const mrp = moneyAmount(onlineMrp);
  const price = moneyAmount(onlinePrice);
  return {
    onlineMrp: mrp == null ? onlineMrp.trim() : mrp.toFixed(2),
    onlinePrice: price == null ? onlinePrice.trim() : price.toFixed(2),
  };
}

function moneyAmount(raw: string): number | null {
  const text = raw.trim();
  if (!/^\d+(\.\d{1,2})?$/.test(text)) return null;
  const [whole] = text.split(".");
  if (whole.length > 10) return null;
  return Number(text);
}

function held(batch: InventoryBatch): boolean {
  return batch.qty > 0 || (batch.looseQty ?? 0) > 0;
}

export function batchStock(batch: InventoryBatch): string {
  const loose = batch.looseQty ?? 0;
  return loose > 0 ? `${batch.qty} + ${loose}` : String(batch.qty);
}

function kolkata(date: Date): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
  }).format(date);
}

function monthIndex(value: string): number {
  const [year, month] = value.split("-").map(Number);
  return year * 12 + month;
}
