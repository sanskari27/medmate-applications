import { BILLING_STORAGE_KEY } from "@/libs/constants";
import type { CartLine, DiscountKind } from "@/libs/utils/billingUtils/model";
import { saleHasData } from "@/store/slices/billing/billingSelectors";
import type { BillingState } from "@/store/slices/billing/billingSlice";

export type BillingDraft = {
  lines: CartLine[];
  patientName: string;
  patientPhone: string;
  walkIn: boolean;
  prescribedBy: string;
  prescriptionNumber: string;
  discountType: DiscountKind;
  discountValue: number;
  draftKey?: string;
};

const DISCOUNT_KINDS = new Set<DiscountKind>(["none", "percent", "flat"]);

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

function isDiscountKind(value: unknown): value is DiscountKind {
  return typeof value === "string" && DISCOUNT_KINDS.has(value as DiscountKind);
}

function isCartLine(value: unknown): value is CartLine {
  if (!isRecord(value)) return false;
  if (typeof value.key !== "string" || typeof value.productId !== "string") return false;
  if (value.batchNo !== null && typeof value.batchNo !== "string") return false;
  if (typeof value.qty !== "number" || !Number.isFinite(value.qty)) return false;
  if (
    value.looseQty !== undefined &&
    (typeof value.looseQty !== "number" || !Number.isFinite(value.looseQty))
  ) {
    return false;
  }
  if (!isDiscountKind(value.discountType)) return false;
  if (value.rate !== undefined && value.rate !== "purchase" && value.rate !== "mrp") return false;
  return typeof value.discountValue === "number" && Number.isFinite(value.discountValue);
}

function isDraft(value: unknown): value is BillingDraft {
  if (!isRecord(value) || !Array.isArray(value.lines) || !value.lines.every(isCartLine)) {
    return false;
  }
  return (
    (value.draftKey === undefined || typeof value.draftKey === "string") &&
    typeof value.patientName === "string" &&
    typeof value.patientPhone === "string" &&
    typeof value.walkIn === "boolean" &&
    typeof value.prescribedBy === "string" &&
    typeof value.prescriptionNumber === "string" &&
    isDiscountKind(value.discountType) &&
    typeof value.discountValue === "number" &&
    Number.isFinite(value.discountValue)
  );
}

function pickDraft(state: BillingState): BillingDraft {
  return {
    lines: state.lines,
    patientName: state.patientName,
    patientPhone: state.patientPhone,
    walkIn: state.walkIn,
    prescribedBy: state.prescribedBy,
    prescriptionNumber: state.prescriptionNumber,
    discountType: state.discountType,
    discountValue: state.discountValue,
    draftKey: state.draftKey ?? undefined,
  };
}

function draftHasData(state: BillingState) {
  return saleHasData(state) || state.walkIn;
}

function readStored(): { accountId: string; draft: BillingDraft } | null {
  const raw = localStorage.getItem(BILLING_STORAGE_KEY);
  if (!raw) return null;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!isRecord(parsed) || typeof parsed.accountId !== "string" || !isDraft(parsed.draft)) {
      return null;
    }
    return { accountId: parsed.accountId, draft: parsed.draft };
  } catch {
    return null;
  }
}

export function readPersistedBilling(accountId: string): BillingDraft | null {
  const stored = readStored();
  if (!stored || stored.accountId !== accountId) return null;
  return stored.draft;
}

export function persistBillingDraft(accountId: string | null, state: BillingState) {
  if (!accountId) return;
  if (draftHasData(state)) {
    localStorage.setItem(
      BILLING_STORAGE_KEY,
      JSON.stringify({ accountId, draft: pickDraft(state) }),
    );
    return;
  }
  const raw = localStorage.getItem(BILLING_STORAGE_KEY);
  if (!raw) return;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (isRecord(parsed) && parsed.accountId === accountId) {
      localStorage.removeItem(BILLING_STORAGE_KEY);
    }
  } catch {
    localStorage.removeItem(BILLING_STORAGE_KEY);
  }
}
