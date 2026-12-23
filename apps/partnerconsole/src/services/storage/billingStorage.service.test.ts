import { afterEach, describe, expect, it } from "vitest";
import { BILLING_STORAGE_KEY } from "@/libs/constants";
import { initialBillingState } from "@/store/slices/billing/billingSlice";
import {
  persistBillingDraft,
  readPersistedBilling,
  type BillingDraft,
} from "./billingStorage.service";

const draft: BillingDraft = {
  lines: [
    {
      key: "med-a",
      productId: "med-a",
      batchNo: "B1",
      qty: 1,
      looseQty: 2,
      discountType: "none",
      discountValue: 0,
    },
  ],
  patientName: "Ada",
  patientPhone: "9886012345",
  walkIn: false,
  prescribedBy: "Rao",
  prescriptionNumber: "RX-1",
  discountType: "flat",
  discountValue: 5,
};

afterEach(() => {
  localStorage.clear();
});

describe("billing draft storage", () => {
  it("returns null for missing, corrupt, and foreign payloads", () => {
    expect(readPersistedBilling("a")).toBeNull();

    localStorage.setItem(BILLING_STORAGE_KEY, "{");
    expect(readPersistedBilling("a")).toBeNull();

    localStorage.setItem(BILLING_STORAGE_KEY, JSON.stringify(null));
    expect(readPersistedBilling("a")).toBeNull();

    localStorage.setItem(BILLING_STORAGE_KEY, JSON.stringify({ accountId: 1, draft }));
    expect(readPersistedBilling("a")).toBeNull();

    localStorage.setItem(BILLING_STORAGE_KEY, JSON.stringify({ accountId: "a", draft: null }));
    expect(readPersistedBilling("a")).toBeNull();

    persistBillingDraft("other", { ...initialBillingState, ...draft });
    expect(readPersistedBilling("a")).toBeNull();
  });

  it("rejects a draft with a broken line or field", () => {
    const bad = [
      { ...draft, lines: "nope" },
      { ...draft, lines: [null] },
      { ...draft, lines: [{ ...draft.lines[0], key: 1 }] },
      { ...draft, lines: [{ ...draft.lines[0], productId: 1 }] },
      { ...draft, lines: [{ ...draft.lines[0], batchNo: 1 }] },
      { ...draft, lines: [{ ...draft.lines[0], qty: "1" }] },
      { ...draft, lines: [{ ...draft.lines[0], qty: Number.NaN }] },
      { ...draft, lines: [{ ...draft.lines[0], looseQty: "2" }] },
      { ...draft, lines: [{ ...draft.lines[0], looseQty: Number.POSITIVE_INFINITY }] },
      { ...draft, lines: [{ ...draft.lines[0], discountType: 1 }] },
      { ...draft, lines: [{ ...draft.lines[0], discountType: "half" }] },
      { ...draft, lines: [{ ...draft.lines[0], discountValue: "0" }] },
      { ...draft, lines: [{ ...draft.lines[0], discountValue: Number.NaN }] },
      { ...draft, lines: [{ ...draft.lines[0], rate: "wholesale" }] },
      { ...draft, draftKey: 1 },
      { ...draft, patientName: 1 },
      { ...draft, patientPhone: 1 },
      { ...draft, walkIn: "no" },
      { ...draft, prescribedBy: 1 },
      { ...draft, prescriptionNumber: 1 },
      { ...draft, discountType: 1 },
      { ...draft, discountType: "half" },
      { ...draft, discountValue: "5" },
      { ...draft, discountValue: Number.NaN },
    ];
    for (const value of bad) {
      localStorage.setItem(BILLING_STORAGE_KEY, JSON.stringify({ accountId: "a", draft: value }));
      expect(readPersistedBilling("a")).toBeNull();
    }
  });

  it("round-trips a sale and a walk-in with no lines", () => {
    persistBillingDraft("a", { ...initialBillingState, ...draft });
    expect(readPersistedBilling("a")).toEqual(draft);

    persistBillingDraft("a", { ...initialBillingState, ...draft, draftKey: "draft-1" });
    expect(readPersistedBilling("a")?.draftKey).toBe("draft-1");

    persistBillingDraft("a", {
      ...initialBillingState,
      lines: [{ ...draft.lines[0]!, batchNo: null, looseQty: undefined }],
    });
    expect(readPersistedBilling("a")?.lines[0]?.batchNo).toBeNull();

    persistBillingDraft("a", { ...initialBillingState, walkIn: true });
    expect(readPersistedBilling("a")?.walkIn).toBe(true);
  });

  it("clears only this account's empty sale", () => {
    persistBillingDraft(null, { ...initialBillingState, ...draft });
    expect(localStorage.getItem(BILLING_STORAGE_KEY)).toBeNull();

    persistBillingDraft("a", initialBillingState);
    expect(localStorage.getItem(BILLING_STORAGE_KEY)).toBeNull();

    persistBillingDraft("a", { ...initialBillingState, ...draft });
    persistBillingDraft("b", initialBillingState);
    expect(readPersistedBilling("a")).toEqual(draft);

    persistBillingDraft("a", initialBillingState);
    expect(readPersistedBilling("a")).toBeNull();

    localStorage.setItem(BILLING_STORAGE_KEY, "{");
    persistBillingDraft("a", initialBillingState);
    expect(localStorage.getItem(BILLING_STORAGE_KEY)).toBeNull();

    localStorage.setItem(BILLING_STORAGE_KEY, JSON.stringify({ accountId: 1 }));
    persistBillingDraft("a", initialBillingState);
    expect(localStorage.getItem(BILLING_STORAGE_KEY)).toBe(JSON.stringify({ accountId: 1 }));

    localStorage.setItem(BILLING_STORAGE_KEY, JSON.stringify(null));
    persistBillingDraft("a", initialBillingState);
    expect(localStorage.getItem(BILLING_STORAGE_KEY)).toBe(JSON.stringify(null));
  });
});
