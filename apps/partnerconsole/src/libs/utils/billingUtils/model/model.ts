import type { InventoryBatch, InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { Offer } from "@/libs/utils/offersUtils/model";

export type DiscountKind = "none" | "percent" | "flat";

export type RateKind = "purchase" | "mrp";

export type Discount = {
  type: DiscountKind;
  value: number;
};

export type CartLine = {
  key: string;
  productId: string;
  batchNo: string | null;
  qty: number;
  looseQty?: number;
  discountType: DiscountKind;
  discountValue: number;
  rate?: RateKind;
};

export function hospitalRate(line: CartLine): RateKind {
  return line.rate === "mrp" ? "mrp" : "purchase";
}

export function sellingBasis(line: CartLine, hospital: boolean): "mrp" | "cost" {
  return hospital && hospitalRate(line) === "purchase" ? "cost" : "mrp";
}

export function purchaseLine(line: CartLine, hospital: boolean) {
  return hospital && hospitalRate(line) === "purchase";
}

export type AddResult = {
  lines: CartLine[];
  error: string | null;
};

export type PricedLine = {
  mrp: number;
  unitOff: number;
  unitPrice: number;
  offerDiscount: number;
  extraDiscount: number;
  discount: number;
  net: number;
  offer: Offer | null;
};

export type GstSplit = {
  gst: number;
  cgst: number;
  sgst: number;
};

export const NO_DISCOUNT: Discount = { type: "none", value: 0 };

export function canOpenBilling(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("billing:read");
}

export function canCharge(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("billing:create");
}

export function kolkataMonth(today = new Date()): string {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
  }).format(today);
  return parts.slice(0, 7);
}

export function sellableBatches(product: InventoryProduct, today = new Date()): InventoryBatch[] {
  const month = kolkataMonth(today);
  return product.batches
    .filter(
      (batch) =>
        (batch.qty > 0 || (Boolean(product.sellLoose) && (batch.looseQty ?? 0) > 0)) &&
        batch.gst != null &&
        batch.expiry >= month,
    )
    .sort(
      (left, right) =>
        left.expiry.localeCompare(right.expiry) || left.batchNo.localeCompare(right.batchNo),
    );
}

export function hintBatch(product: InventoryProduct, today = new Date()): InventoryBatch | null {
  return sellableBatches(product, today)[0] ?? null;
}

export function sellableUnits(product: InventoryProduct, today = new Date()): number {
  return sellableBatches(product, today).reduce((sum, batch) => sum + batch.qty, 0);
}

export function searchResults(products: InventoryProduct[], query: string): InventoryProduct[] {
  const text = query.trim().toLowerCase();
  if (!text) return [];
  const exact = products.filter((product) => product.productId.toLowerCase() === text);
  const rest = products.filter((product) => {
    if (exact.includes(product)) return false;
    const haystack =
      `${product.name} ${product.composition ?? ""} ${product.productId}`.toLowerCase();
    return haystack.includes(text);
  });
  return [...exact, ...rest].slice(0, 8);
}

export function addProduct(
  lines: CartLine[],
  product: InventoryProduct,
  today = new Date(),
): AddResult {
  if (product.prescriptionRequired == null) {
    return { lines, error: "Prescription status is unknown" };
  }
  const batches = sellableBatches(product, today);
  if (batches.length === 0) {
    const unsold = product.batches.some(
      (batch) =>
        (batch.qty > 0 || (batch.looseQty ?? 0) > 0) && batch.expiry >= kolkataMonth(today),
    );
    return { lines, error: unsold ? "GST rate is unknown" : "Out of stock" };
  }
  const same = lines.filter((line) => line.productId === product.productId);
  if (same.length === 0) {
    return {
      lines: [
        ...lines,
        {
          key: nextKey(lines),
          productId: product.productId,
          batchNo: batches[0].batchNo,
          ...opening(),
          ...NO_DISCOUNT_LINE,
        },
      ],
      error: null,
    };
  }
  const last = same[same.length - 1];
  if (!last?.batchNo) return { lines, error: null };
  const batch = batches.find((item) => item.batchNo === last.batchNo);
  if (!batch) {
    return {
      lines: [
        ...lines,
        {
          key: nextKey(lines),
          productId: product.productId,
          batchNo: batches[0].batchNo,
          ...opening(),
          ...NO_DISCOUNT_LINE,
        },
      ],
      error: null,
    };
  }
  if (last.qty >= batch.qty) {
    const tablets = (last.looseQty ?? 0) + 1;
    const pack = product.unitsPerPack ?? 0;
    if (product.sellLoose && pack >= 2 && tablets < pack && tablets <= (batch.looseQty ?? 0)) {
      return {
        lines: lines.map((line) => (line.key === last.key ? { ...line, looseQty: tablets } : line)),
        error: null,
      };
    }
    return { lines, error: `Only ${batch.qty} left` };
  }
  return {
    lines: lines.map((line) => (line.key === last.key ? { ...line, qty: line.qty + 1 } : line)),
    error: null,
  };
}

export function chooseBatch(
  lines: CartLine[],
  key: string,
  batchNo: string,
  product: InventoryProduct,
  today = new Date(),
): CartLine[] {
  const batch = sellableBatches(product, today).find((item) => item.batchNo === batchNo);
  if (!batch) return lines;
  const current = lines.find((line) => line.key === key);
  if (!current) return lines;
  const other = lines.find(
    (line) => line.key !== key && line.productId === current.productId && line.batchNo === batchNo,
  );
  if (!other) {
    return lines.map((line) => (line.key === key ? { ...line, batchNo } : line));
  }
  const qty = other.qty + current.qty;
  const looseQty = (other.looseQty ?? 0) + (current.looseQty ?? 0);
  return lines
    .filter((line) => line.key !== key)
    .map((line) => (line.key === other.key ? { ...line, qty, looseQty } : line));
}

function opening(): { qty: number } {
  return { qty: 0 };
}

export function setLineRate(lines: CartLine[], key: string, rate: RateKind): CartLine[] {
  return lines.map((line) =>
    line.key === key
      ? {
          ...line,
          rate,
          ...(rate === "purchase" ? NO_DISCOUNT_LINE : {}),
        }
      : line,
  );
}

export function setLineDiscount(
  lines: CartLine[],
  key: string,
  type: DiscountKind,
  value: number,
): CartLine[] {
  const discount = cleanDiscount(type, value);
  return lines.map((line) =>
    line.key === key
      ? { ...line, discountType: discount.type, discountValue: discount.value }
      : line,
  );
}

export function cleanDiscount(type: DiscountKind, value: number): Discount {
  if (type === "none" || !Number.isFinite(value) || value <= 0) {
    return { type, value: 0 };
  }
  return { type, value: round2(value) };
}

export function discountCap(role: string | null | undefined): number {
  return role === "owner" ? 100 : 10;
}

export function priceAfterOffer(offers: Offer[], productId: string, mrp: number): number {
  const offer = winningOffer(offers, productId, mrp);
  const unitOff = offer ? unitSaving(offer, mrp) : 0;
  return round2(mrp - unitOff);
}

export function lineDiscountProblem(
  role: string | null | undefined,
  type: DiscountKind,
  value: number,
  afterOffer: number,
  rate: number,
  allowBelowCost = false,
): string | null {
  const cap = discountOverCap(role, type, value, afterOffer);
  if (cap) return cap;
  const extra = discountAmount({ type, value }, afterOffer);
  const unit = round2(afterOffer - extra);
  if (extra > 0 && unit <= 0) return BELOW_COST;
  if (!allowBelowCost && extra > 0 && rate > 0 && unit < rate) return BELOW_COST;
  return null;
}

export function billDiscountProblem(
  role: string | null | undefined,
  type: DiscountKind,
  value: number,
  net: number,
  costFloor: number,
  allowBelowCost = false,
  lineExtra = 0,
): string | null {
  const cap = discountOverCap(role, type, value, net);
  if (cap) return cap;
  const off = discountAmount({ type, value }, net);
  // The server counts the row discounts and the bill discount against one cap.
  const share = discountCap(role);
  if (off > 0 && round2(lineExtra + off) > round2(((net + lineExtra) * share) / 100)) {
    return `Row and bill discounts together cannot be more than ${share}%. Enter a smaller amount.`;
  }
  const payable = round2(net - off);
  if (off > 0 && payable <= 0) return BELOW_COST;
  if (!allowBelowCost && off > 0 && costFloor > 0 && payable < costFloor) {
    return BELOW_COST;
  }
  return null;
}

function discountOverCap(
  role: string | null | undefined,
  type: DiscountKind,
  value: number,
  base: number,
): string | null {
  if (type === "none" || !Number.isFinite(value) || value <= 0) return null;
  const cap = discountCap(role);
  const limit = round2((base * cap) / 100);
  const asked = type === "percent" ? round2((base * value) / 100) : round2(value);
  if (type === "percent" && value > cap) return percentCapMessage(role, cap);
  if (asked > limit) return flatCapMessage(role, cap, limit);
  return null;
}

const BELOW_COST =
  "This discount would bring the selling price below cost. Enter a smaller amount.";

function percentCapMessage(role: string | null | undefined, cap: number): string {
  if (role === "owner") return "Discount cannot be more than 100%.";
  return `Staff can give up to ${cap}% off. Enter ${cap} or less.`;
}

function flatCapMessage(role: string | null | undefined, cap: number, limit: number): string {
  const rupees = `₹${limit.toFixed(2)}`;
  if (role === "owner") {
    return `Discount cannot be more than ${rupees} (100% of this amount). Enter ${rupees} or less.`;
  }
  return `Staff can give up to ${rupees} off this amount (${cap}%). Enter ${rupees} or less.`;
}

export function setPart(
  lines: CartLine[],
  key: string,
  strips: number,
  tablets: number,
  pack: number,
): CartLine[] {
  let nextStrips = Number.isFinite(strips) ? Math.max(0, Math.floor(strips)) : 0;
  let nextTablets = Number.isFinite(tablets) ? Math.max(0, Math.floor(tablets)) : 0;
  if (pack >= 2 && nextTablets >= pack) {
    nextStrips += Math.floor(nextTablets / pack);
    nextTablets %= pack;
  }
  return lines.map((line) =>
    line.key === key ? { ...line, qty: nextStrips, looseQty: nextTablets } : line,
  );
}

function fits(
  product: InventoryProduct,
  batch: InventoryBatch,
  strips: number,
  tablets: number,
): boolean {
  if (strips < 0 || tablets < 0 || strips + tablets < 1) return false;
  if (tablets === 0) return strips >= 1 && strips <= batch.qty;
  if (!product.sellLoose || product.unitsPerPack == null) return false;
  if (tablets >= product.unitsPerPack) return false;
  const extra = tablets > (batch.looseQty ?? 0) ? 1 : 0;
  return strips + extra <= batch.qty;
}

export function setQuantity(lines: CartLine[], key: string, qty: number): CartLine[] {
  const next = Math.floor(qty);
  if (!Number.isFinite(next)) return lines;
  return lines.map((line) => {
    if (line.key !== key) return line;
    return { ...line, qty: Math.max(0, next) };
  });
}

export type StockWarning = {
  key: string;
  message: string;
  lines: CartLine[] | null;
};

export function stockWarning(
  lines: CartLine[],
  products: InventoryProduct[],
  today = new Date(),
): StockWarning | null {
  for (const line of lines) {
    const product = products.find((item) => item.productId === line.productId);
    if (!product) continue;
    const warning = lineStockWarning(lines, line, product, today);
    if (warning) return warning;
  }
  return null;
}

export function round2(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

export function winningOffer(offers: Offer[], productId: string, mrp: number): Offer | null {
  let best: Offer | null = null;
  let saving = 0;
  for (const offer of offers) {
    if (!offer.active || !matches(offer, productId)) continue;
    const unit = unitSaving(offer, mrp);
    if (unit <= 0) continue;
    if (unit > saving || (unit === saving && preferred(offer, best as Offer))) {
      best = offer;
      saving = unit;
    }
  }
  return best;
}

export function priceLine(
  offers: Offer[],
  productId: string,
  mrp: number,
  qty: number,
  extra: Discount = NO_DISCOUNT,
): PricedLine {
  const offer = winningOffer(offers, productId, mrp);
  const unitOff = offer ? unitSaving(offer, mrp) : 0;
  const afterOffer = round2(mrp - unitOff);
  const extraUnit = discountAmount(extra, afterOffer);
  const unitPrice = round2(afterOffer - extraUnit);
  return {
    mrp,
    unitOff,
    unitPrice,
    offerDiscount: round2(unitOff * qty),
    extraDiscount: round2(extraUnit * qty),
    discount: round2((unitOff + extraUnit) * qty),
    net: round2(unitPrice * qty),
    offer,
  };
}

export function includedGst(amount: number, rate: number): GstSplit {
  if (!Number.isFinite(amount) || amount <= 0 || !Number.isFinite(rate) || rate <= 0) {
    return { gst: 0, cgst: 0, sgst: 0 };
  }
  const gst = round2(amount - amount / (1 + rate / 100));
  const cgst = round2(gst / 2);
  const sgst = round2(gst - cgst);
  return { gst, cgst, sgst };
}

export function discountAmount(discount: Discount, base: number): number {
  if (discount.type === "percent") return round2((base * Math.max(discount.value, 0)) / 100);
  if (discount.type === "flat") return round2(Math.min(Math.max(discount.value, 0), base));
  return 0;
}

export function phoneReady(phone: string): boolean {
  return /^[0-9]{10}$/.test(phone);
}

export const WALK_IN_NAME = "Walk - In";
export const WALK_IN_PHONE = "9999999999";

export function collectedAmount(cashReceived: string, payable: number): number {
  if (cashReceived.trim() === "") return payable;
  const received = Number(cashReceived);
  if (!Number.isFinite(received) || received < 0) return 0;
  return received > payable ? payable : round2(received);
}

export function settleBlockReason(input: {
  walkIn: boolean;
  tender: string;
  cashReceived: string;
  payable: number;
}): string | null {
  if (input.walkIn && input.tender === "udhaar") {
    return "Walk-in bills cannot go on udhaar.";
  }
  if (
    input.walkIn &&
    input.tender !== "udhaar" &&
    collectedAmount(input.cashReceived, input.payable) < input.payable
  ) {
    return "Walk-in bills must be paid in full.";
  }
  return null;
}

export function chargeBlockReason(input: {
  lines: CartLine[];
  products: InventoryProduct[];
  patientName: string;
  patientPhone: string;
  today?: Date;
  basis?: "mrp" | "cost";
}): string | null {
  if (input.lines.length === 0) return "Add at least one product to this bill.";
  if (!input.patientName.trim()) {
    return input.basis === "cost"
      ? "Choose a hospital for this bill."
      : "Enter the customer's name.";
  }
  if (!phoneReady(input.patientPhone)) return "Enter a 10-digit phone number.";
  for (const line of input.lines) {
    const product = input.products.find((item) => item.productId === line.productId);
    if (!product || !line.batchNo) return "Choose a batch for every item.";
    const batch = sellableBatches(product, input.today).find(
      (item) => item.batchNo === line.batchNo,
    );
    if (!batch) return "Enter a quantity of at least 1 that is still in stock.";
    if (purchaseLine(line, input.basis === "cost") && !(Number(batch.rate) > 0)) {
      return "This batch has no purchase rate. Choose another batch or set the rate first.";
    }
    const tablets = line.looseQty ?? 0;
    if (line.qty < 1 && tablets < 1) {
      return "Enter a quantity of at least 1 that is still in stock.";
    }
    if (!fits(product, batch, line.qty, tablets)) {
      if (tablets > 0 && (!product.sellLoose || tablets >= (product.unitsPerPack ?? 0))) {
        return "Enter a loose quantity below one strip, or sell full strips instead.";
      }
      return "Quantity is more than stock for this batch. Enter a lower quantity or split across batches.";
    }
  }
  return null;
}

export function chargeReady(input: {
  lines: CartLine[];
  products: InventoryProduct[];
  patientName: string;
  patientPhone: string;
  today?: Date;
  basis?: "mrp" | "cost";
}): boolean {
  return chargeBlockReason(input) == null;
}

function matches(offer: Offer, productId: string): boolean {
  if (offer.scope === "product") return offer.target === productId;
  return offer.scope === "all";
}

function preferred(offer: Offer, current: Offer): boolean {
  const product = offer.scope === "product";
  const currentProduct = current.scope === "product";
  if (product !== currentProduct) return product;
  return offerNumber(offer.id) > offerNumber(current.id);
}

function offerNumber(id: string): number {
  const part = id.split("-").pop();
  const value = Number(part);
  return Number.isFinite(value) ? value : 0;
}

function unitSaving(offer: Offer, mrp: number): number {
  const value = Number(offer.value);
  const amount = Number.isFinite(value) ? value : 0;
  if (offer.type === "pct") return round2((mrp * amount) / 100);
  return round2(Math.min(amount, mrp));
}

const NO_DISCOUNT_LINE = { discountType: "none" as const, discountValue: 0 };

function lineStockWarning(
  lines: CartLine[],
  line: CartLine,
  product: InventoryProduct,
  today: Date,
): StockWarning | null {
  if (!line.batchNo) return null;
  const batches = sellableBatches(product, today);
  const batch = batches.find((item) => item.batchNo === line.batchNo);
  if (!batch) return null;
  const room = Math.max(0, batch.qty - reserved(lines, line.productId, line.batchNo, line.key));
  if (line.qty <= room) return null;
  let need = line.qty - room;
  const allocations: { batchNo: string; qty: number }[] = [];
  for (const other of batches) {
    if (other.batchNo === line.batchNo) continue;
    const free = other.qty - reserved(lines, line.productId, other.batchNo, line.key);
    if (free <= 0) continue;
    const take = Math.min(free, need);
    allocations.push({ batchNo: other.batchNo, qty: take });
    need -= take;
    if (need === 0) break;
  }
  if (need > 0 || allocations.length === 0) {
    const total = batches.reduce(
      (sum, item) =>
        sum + Math.max(0, item.qty - reserved(lines, line.productId, item.batchNo, line.key)),
      0,
    );
    return { key: line.key, message: `Only ${total} in stock`, lines: null };
  }
  const add = allocations.map((item) => `${item.qty} from ${item.batchNo}`).join(" and ");
  return {
    key: line.key,
    message: `Only ${room} in this batch — add ${add}?`,
    lines: applySplit(lines, line, room, allocations),
  };
}

function applySplit(
  lines: CartLine[],
  line: CartLine,
  room: number,
  allocations: { batchNo: string; qty: number }[],
): CartLine[] {
  const [first, ...rest] = allocations;
  const pending = room >= 1 ? allocations : rest;
  let next =
    room >= 1
      ? lines.map((item) => (item.key === line.key ? { ...item, qty: room } : item))
      : lines.map((item) =>
          item.key === line.key ? { ...item, batchNo: first.batchNo, qty: first.qty } : item,
        );
  for (const allocation of pending) {
    next = [
      ...next,
      {
        key: nextKey(next),
        productId: line.productId,
        batchNo: allocation.batchNo,
        qty: allocation.qty,
        ...NO_DISCOUNT_LINE,
      },
    ];
  }
  return next;
}

function reserved(lines: CartLine[], productId: string, batchNo: string, exceptKey: string) {
  return lines.reduce((sum, line) => {
    if (line.key === exceptKey || line.productId !== productId || line.batchNo !== batchNo) {
      return sum;
    }
    return sum + line.qty;
  }, 0);
}

function nextKey(lines: CartLine[]): string {
  const used = lines.reduce((max, line) => {
    const value = Number(line.key.slice(5));
    return Number.isFinite(value) ? Math.max(max, value) : max;
  }, 0);
  return `line-${used + 1}`;
}
