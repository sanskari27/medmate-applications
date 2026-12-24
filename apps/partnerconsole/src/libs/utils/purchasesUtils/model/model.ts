import { displayDateTime, kolkataDay } from "@/libs/utils/dateUtils";
import { inr as formatInr } from "@/libs/utils/moneyUtils";

export const inr = formatInr;
export const inr2 = formatInr;

export type PurchaseAccess = {
  create: boolean;
  returnBill: boolean;
};

export const RETURN_LINE_REASONS = [
  "Expired",
  "Damaged",
  "Near expiry",
  "Excess stock",
  "Wrong item",
  "Other",
] as const;

export type PurchaseLine = {
  position: number;
  productId: string;
  name: string;
  batchNo: string;
  expiry: string;
  qty: number;
  freeQty: number;
  rate: string;
  /** The trade discount in percent. The amount is after it. */
  discount: string;
  mrp: string;
  gst: number;
  amount: string;
  returnedQty: number;
  returnedFree: number;
  onHand: number;
  reason?: string | null;
};

export type PurchaseDocument = {
  id: string;
  type: "purchase" | "return";
  purchaseId: string | null;
  distributorId: string;
  distributorName: string;
  invoiceNo: string;
  invoiceDate: string;
  recordedAt: string;
  taxable: string;
  gst: string;
  /** The supplier is in another state, so the tax is IGST. */
  interstate: boolean;
  total: string;
  ledgerAmount: number;
  units: number;
  lines: PurchaseLine[];
  reason?: string | null;
};

export type PurchaseStats = {
  purchasesThisMonth: string;
  purchaseCount: number;
  outstanding: number;
  returnsThisMonth: string;
  returnCount: number;
};

export type PurchaseList = {
  purchases: PurchaseDocument[];
  stats: PurchaseStats;
  page?: number;
  size?: number;
  total?: number;
};

export type PurchaseOne = { purchase: PurchaseDocument };

export type MedicineHit = {
  productId: string;
  name: string;
  marketer: string | null;
  pack: string | null;
  mrp: string;
};

export type MedicineSnapshot = MedicineHit & {
  composition: string | null;
  form: string | null;
  type: string | null;
};

export type DraftLine = {
  key: string;
  productId: string;
  name: string;
  batchNo: string;
  expiry: string;
  qty: string;
  freeQty: string;
  rate: string;
  discount: string;
  mrp: string;
  gst: string;
};

export type PurchaseDraft = {
  distributorId: string;
  invoiceNo: string;
  invoiceDate: string;
  lines: DraftLine[];
};

const GST = new Set(["0", "5", "12", "18"]);

export function canOpenPurchases(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("purchases:read");
}

export function purchaseAccess(
  role: string | null | undefined,
  permissions: string[] | undefined,
): PurchaseAccess {
  const owner = role === "owner";
  const keys = permissions ?? [];
  return {
    create: owner || keys.includes("purchases:create"),
    returnBill: owner || keys.includes("purchases:return"),
  };
}

export function moneyTone(amount: number): string {
  if (amount > 0) return "text-[#b4232a]";
  if (amount < 0) return "text-green";
  return "text-dark";
}

export function typeLabel(type: PurchaseDocument["type"]): string {
  return type === "return" ? "Return" : "Purchase";
}

export function formatWhen(value: string): string {
  return displayDateTime(value);
}

export function blankLine(): DraftLine {
  return {
    key: crypto.randomUUID(),
    productId: "",
    name: "",
    batchNo: "",
    expiry: "",
    qty: "",
    freeQty: "0",
    rate: "",
    discount: "",
    mrp: "",
    gst: "",
  };
}

export function lineComplete(line: DraftLine): boolean {
  const qty = Number(line.qty);
  const free = Number(line.freeQty || "0");
  return (
    line.productId.trim().length > 0 &&
    line.batchNo.trim().length > 0 &&
    /^\d{4}-(0[1-9]|1[0-2])$/.test(line.expiry) &&
    Number.isInteger(qty) &&
    qty >= 0 &&
    Number.isInteger(free) &&
    free >= 0 &&
    qty + free > 0 &&
    moneyOk(line.rate) &&
    discountOk(line.discount) &&
    moneyOk(line.mrp) &&
    GST.has(line.gst)
  );
}

export function draftProblem(draft: PurchaseDraft, today = new Date()): string | null {
  if (!draft.distributorId.trim()) return "Choose the distributor for this purchase.";
  if (!draft.invoiceNo.trim()) return "Enter the supplier invoice number.";
  if (!/^\d{4}-\d{2}-\d{2}$/.test(draft.invoiceDate)) {
    return "Enter the invoice date as YYYY-MM-DD.";
  }
  const complete = draft.lines.filter(lineComplete);
  if (complete.length === 0) {
    return "Add at least one complete line with product, batch, quantity, and prices.";
  }
  if (complete.some((line) => batchExpired(line.expiry, today))) {
    return "Batch is expired. Enter an expiry of this month or later.";
  }
  return null;
}

export function rateOverMrp(draft: PurchaseDraft): string | null {
  if (
    draft.lines.some(
      (line) => moneyOk(line.rate) && moneyOk(line.mrp) && Number(line.rate) > Number(line.mrp),
    )
  ) {
    return "Purchase rate is higher than MRP. Check the rate before you save.";
  }
  return null;
}

export function batchExpired(expiry: string, today = new Date()): boolean {
  return /^\d{4}-(0[1-9]|1[0-2])$/.test(expiry) && expiry < kolkataDay(today).slice(0, 7);
}

export function draftReady(draft: PurchaseDraft): boolean {
  return draftProblem(draft) == null;
}

export function purchasePayload(draft: PurchaseDraft) {
  return {
    distributorId: draft.distributorId,
    invoiceNo: draft.invoiceNo.trim(),
    invoiceDate: draft.invoiceDate,
    lines: draft.lines.filter(lineComplete).map((line) => ({
      productId: line.productId,
      batchNo: line.batchNo.trim(),
      expiry: line.expiry,
      qty: Number(line.qty),
      freeQty: Number(line.freeQty || "0"),
      rate: Number(line.rate),
      discount: Number(line.discount),
      mrp: Number(line.mrp),
      gst: Number(line.gst),
    })),
  };
}

/** An empty discount is no discount. */
export function discountOk(value: string): boolean {
  return value.trim() === "" || (moneyOk(value) && Number(value) <= 100);
}

/** What the supplier charges before tax. */
export function taxableOf(rate: number, qty: number, discount: string): number {
  return (rate * qty * (100 - Number(discount))) / 100;
}

export function discountLabel(discount: string): string {
  return Number(discount) > 0 ? `${Number(discount)}%` : "—";
}

export function lineReturnReason(header: string, line: string | undefined): string | undefined {
  const picked = line?.trim();
  if (picked) return picked;
  return undefined;
}

export function canReturn(document: PurchaseDocument): boolean {
  return document.lines.some((line) => {
    const billed = line.qty - line.returnedQty;
    const free = line.freeQty - line.returnedFree;
    return billed + free > 0 && line.onHand > 0;
  });
}

function moneyOk(value: string): boolean {
  if (!/^\d+(\.\d{1,2})?$/.test(value.trim())) return false;
  return Number(value) >= 0;
}
