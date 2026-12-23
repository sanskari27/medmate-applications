import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { StockAdjustment } from "@/libs/utils/inventoryUtils/model";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { AdjustmentsDialog } from ".";

function row(patch: Partial<StockAdjustment> = {}): StockAdjustment {
  return {
    code: "ADJ-2",
    reason: "count",
    note: "Shelf check",
    productId: "p1",
    name: "Crocin",
    batchNo: "B1",
    qtyBefore: 7,
    qtyAfter: 6,
    looseBefore: 4,
    looseAfter: 2,
    expiryBefore: "2027-03",
    expiryAfter: "2027-03",
    rateBefore: "10.00",
    rateAfter: "10.00",
    mrpBefore: "18.00",
    mrpAfter: "18.00",
    gstBefore: 12,
    gstAfter: 12,
    at: "2026-12-20T09:00:00Z",
    ...patch,
  };
}

const rows = [
  row(),
  row({
    code: "ADJ-1",
    reason: "opening",
    note: null,
    productId: "p2",
    name: "Dolo",
    qtyBefore: 0,
    qtyAfter: 12,
    looseBefore: 0,
    looseAfter: 0,
    expiryBefore: null,
    rateBefore: null,
    mrpBefore: null,
    gstBefore: null,
  }),
  row({
    code: "ADJ-3",
    reason: "correction",
    note: null,
    name: "Azee",
    productId: "p3",
    qtyAfter: 7,
    looseAfter: 4,
    expiryAfter: "2027-05",
    rateAfter: "11.00",
    mrpAfter: "19.00",
    gstBefore: null,
    gstAfter: 5,
  }),
  row({
    code: "ADJ-4",
    note: null,
    name: "Same",
    productId: "p4",
    qtyAfter: 7,
    looseAfter: 4,
  }),
];

let urls: string[];
let answer: () => { body: unknown; status?: number };

function open() {
  const onClose = vi.fn();
  render(
    <Provider store={createAppStore()}>
      <AdjustmentsDialog onClose={onClose} />
    </Provider>,
  );
  return onClose;
}

beforeEach(() => {
  urls = [];
  answer = () => ({ body: { adjustments: rows, page: 1, size: 25, total: 30 } });
  writeSession({
    accessToken: "access",
    refreshToken: "refresh",
    expiresIn: 900,
    account: {
      id: "account-id",
      accountType: "pharmacy",
      phone: "+919876543210",
      displayName: "Ada",
      pharmacyId: "pharmacy-1",
      pharmacyRole: "owner",
      verificationStatus: "approved",
      rejection: null,
      subtypes: [],
      permissions: [],
      pinSetupRequired: false,
    },
  });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      urls.push(String(input));
      const { body, status = 200 } = answer();
      return new Response(JSON.stringify(body), {
        status,
        headers: { "content-type": "application/json" },
      });
    }),
  );
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("AdjustmentsDialog", () => {
  it("lists what each adjustment changed", async () => {
    const onClose = open();
    expect(screen.getByText("Loading past adjustments")).toBeTruthy();
    expect(await screen.findByText("Packs 7 to 6, loose 4 to 2")).toBeTruthy();
    expect(screen.getByText("Shelf check")).toBeTruthy();
    expect(screen.getAllByText("Stock count")).toHaveLength(2);
    expect(screen.getByText("Opening stock")).toBeTruthy();
    expect(screen.getByText("Packs 0 to 12")).toBeTruthy();
    expect(
      screen.getByText(
        "Expiry 2027-03 to 2027-05, rate ₹10.00 to ₹11.00, MRP ₹18.00 to ₹19.00, GST not set to 5%",
      ),
    ).toBeTruthy();
    expect(screen.getByText("No change")).toBeTruthy();
    expect(urls[0]).toMatch(/\/pharmacy\/stock-adjustments\?page=1&size=25$/);
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });

  it("pages, and shows one medicine from page 1", async () => {
    open();
    await screen.findByText("Packs 0 to 12");
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    await waitFor(() => expect(urls.at(-1)).toContain("page=2"));
    fireEvent.click(await screen.findByRole("button", { name: "Show only Dolo" }));
    await waitFor(() => expect(urls.at(-1)).toContain("page=1&size=25&productId=p2"));
    fireEvent.click(await screen.findByRole("button", { name: "Show all medicines" }));
    await waitFor(() => expect(urls.at(-1)).toMatch(/page=1&size=25$/));
  });

  it("shows an empty list and a load error", async () => {
    answer = () => ({ body: { adjustments: [], page: 1, size: 25, total: 0 } });
    open();
    expect(await screen.findByText("No stock adjustments yet.")).toBeTruthy();
    cleanup();
    answer = () => ({ body: { detail: "Try later" }, status: 503 });
    open();
    expect(await screen.findByText("Try later")).toBeTruthy();
  });
});
