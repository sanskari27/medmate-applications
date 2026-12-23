import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { AdjustStockDialog } from ".";

const session: Session = {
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
};

const held = {
  productId: "p2",
  name: "Dolo",
  marketer: null,
  pack: "Strip",
  looselySellable: true,
  unitsPerPack: 10,
  batches: [
    { batchNo: "D1", expiry: "2027-03", qty: 7, looseQty: 4, rate: "10.00", mrp: "18.00" },
    { batchNo: "D2", expiry: "2027-05", qty: 3, rate: "11.00", mrp: "18.00", gst: 12 },
  ],
};

let posts: { key: string | null; body: unknown }[];
let status: number;
let searchStatus: number;

function json(body: unknown, code = 200) {
  return new Response(JSON.stringify(body), {
    status: code,
    headers: { "content-type": "application/json" },
  });
}

function open(store = createAppStore()) {
  const onClose = vi.fn();
  render(
    <Provider store={store}>
      <AdjustStockDialog onClose={onClose} />
    </Provider>,
  );
  return onClose;
}

function type(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

const save = () => screen.getByRole("button", { name: "Save stock" }) as HTMLButtonElement;

beforeEach(() => {
  posts = [];
  status = 200;
  searchStatus = 200;
  writeSession(session);
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.includes("/stock-adjustments")) {
        posts.push({
          key: new Headers(init?.headers).get("Idempotency-Key"),
          body: JSON.parse(String(init?.body)),
        });
        if (status !== 200) return json({ detail: "This batch is already on the shelf" }, status);
        return json({ adjustment: { code: "ADJ-1", lines: [] } });
      }
      if (searchStatus !== 200) return json({ detail: "Search is down" }, searchStatus);
      if (url.includes("/medicines/search")) {
        const none = url.includes("zzz");
        return json({
          medicines: none
            ? []
            : [{ productId: "p1", name: "Crocin", marketer: "GSK", pack: "10 tab", mrp: "20.00" }],
        });
      }
      return json({ products: [held] });
    }),
  );
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("AdjustStockDialog", () => {
  it("posts opening stock and retries with the same key", async () => {
    const onClose = open();
    expect(save().disabled).toBe(true);
    type("Add a medicine", "zzz");
    expect(await screen.findByText("No medicines match your search.")).toBeTruthy();
    type("Add a medicine", "cro");
    fireEvent.click(await screen.findByRole("button", { name: "Crocin · 10 tab · GSK" }));
    expect(screen.getByText("Enter the batch for Crocin.")).toBeTruthy();
    type("Batch", "C1");
    type("Expiry", "2099-01");
    type("Quantity", "12");
    type("Rate ₹", "14.50");
    type("GST %", "12");
    type("Note", "Go live");
    expect((screen.getByLabelText("MRP ₹") as HTMLInputElement).value).toBe("20.00");
    status = 409;
    fireEvent.click(save());
    expect(await screen.findByText("This batch is already on the shelf")).toBeTruthy();
    expect(onClose).not.toHaveBeenCalled();
    status = 200;
    fireEvent.click(save());
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(posts[1]).toEqual(posts[0]);
    expect(posts[0]?.key).toBeTruthy();
    expect(posts[0]?.body).toEqual({
      reason: "opening",
      note: "Go live",
      lines: [
        {
          productId: "p1",
          batchNo: "C1",
          expiry: "2099-01",
          qty: 12,
          freeQty: 0,
          rate: 14.5,
          mrp: 20,
          gst: 12,
        },
      ],
    });
  });

  it("counts packs and loose units of a held batch", async () => {
    const onClose = open();
    type("Why the stock changes", "count");
    type("Add a medicine", "dol");
    fireEvent.click(await screen.findByRole("button", { name: "Dolo · Strip" }));
    type("Add a medicine", "dolo");
    fireEvent.click(await screen.findByRole("button", { name: "Dolo · Strip" }));
    fireEvent.change(screen.getAllByLabelText("Counted")[1]!, { target: { value: "9" } });
    expect(
      screen.getAllByLabelText("Counted").map((field) => (field as HTMLInputElement).value),
    ).toEqual(["", "9"]);
    const [first, second] = screen.getAllByRole("group", { name: "Dolo" });
    fireEvent.click(within(second!).getByRole("button", { name: "Remove Dolo" }));
    expect(screen.getAllByRole("group", { name: "Dolo" })).toHaveLength(1);
    expect(first).toBeTruthy();
    type("Batch", "D1");
    expect(screen.getByText("Stock now: 7 + 4 loose")).toBeTruthy();
    type("Batch", "D2");
    expect(screen.getByText("Stock now: 3")).toBeTruthy();
    type("Batch", "");
    expect(screen.queryByText(/Stock now/)).toBeNull();
    type("Batch", "D1");
    type("Counted", "6");
    type("Counted loose", "2");
    fireEvent.click(save());
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(posts[0]?.body).toEqual({
      reason: "count",
      lines: [{ productId: "p2", batchNo: "D1", qty: 6, looseQty: 2 }],
    });
  });

  it("keeps the key for the same content after the dialog closes, until it is saved", async () => {
    const store = createAppStore();
    async function writeOff(qty: string, batches = ["D1", "D2"]) {
      const onClose = open(store);
      type("Why the stock changes", "damaged");
      for (const [at, batch] of batches.entries()) {
        type("Add a medicine", "dolo");
        fireEvent.click(await screen.findByRole("button", { name: "Dolo · Strip" }));
        fireEvent.change(screen.getAllByLabelText("Batch")[at]!, { target: { value: batch } });
        fireEvent.change(screen.getAllByLabelText("Quantity")[at]!, { target: { value: qty } });
      }
      const sent = posts.length;
      fireEvent.click(save());
      if (status === 200) await waitFor(() => expect(onClose).toHaveBeenCalled());
      else await screen.findByRole("alert");
      expect(posts).toHaveLength(sent + 1);
      cleanup();
      return posts.at(-1)?.key;
    }
    status = 503;
    const first = await writeOff("2");
    const changed = await writeOff("3");
    expect(changed).not.toBe(first);
    status = 200;
    // The same lines in another order are the same write-off.
    expect(await writeOff("2", ["D2", "D1"])).toBe(first);
    expect(await writeOff("2")).not.toBe(first);
    expect(await writeOff("3")).toBe(changed);
  });

  it("corrects a batch and clears the lines when the reason changes", async () => {
    const onClose = open();
    type("Why the stock changes", "correction");
    type("Add a medicine", "dol");
    fireEvent.click(await screen.findByRole("button", { name: "Dolo · Strip" }));
    type("Batch", "D2");
    type("MRP ₹", "19");
    fireEvent.click(save());
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(posts[0]?.body).toEqual({
      reason: "correction",
      lines: [{ productId: "p2", batchNo: "D2", mrp: 19 }],
    });
    type("Why the stock changes", "lost");
    expect(screen.queryByRole("group", { name: "Dolo" })).toBeNull();
  });

  it("shows a search error and drops an answer that came too late", async () => {
    searchStatus = 500;
    open();
    type("Add a medicine", "cro");
    expect(await screen.findByText("Search is down")).toBeTruthy();
    cleanup();
    for (const answer of ["resolve", "reject"] as const) {
      let finish: () => void = () => undefined;
      vi.stubGlobal(
        "fetch",
        vi.fn(
          () =>
            new Promise((resolve) => {
              finish = () => resolve(json({ medicines: [] }, answer === "resolve" ? 200 : 500));
            }),
        ),
      );
      open();
      type("Add a medicine", "cro");
      await waitFor(() => expect(fetch).toHaveBeenCalled());
      type("Why the stock changes", "count");
      finish();
      await new Promise((resolve) => setTimeout(resolve, 20));
      expect(screen.queryByText("No medicines match your search.")).toBeNull();
      expect(screen.queryByRole("alert")).toBeNull();
      cleanup();
    }
  });
});
