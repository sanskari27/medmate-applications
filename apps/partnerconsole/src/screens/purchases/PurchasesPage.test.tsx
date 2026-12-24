import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { canOpenPurchases } from ".";
import { PurchasesPage } from "./PurchasesPage";
import { Header } from "@/components/organisms/Header/Header";
import { PageChromeProvider } from "@/components/organisms/PageChrome/PageChromeContext";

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

const purchases = {
  purchases: [
    {
      id: "PUR-001",
      type: "purchase",
      purchaseId: null,
      distributorId: "DST-001",
      distributorName: "Bengaluru Pharma",
      invoiceNo: "INV-1",
      invoiceDate: "2026-11-01",
      recordedAt: "2026-11-12T04:00:00Z",
      taxable: "21.00",
      gst: "0.00",
      interstate: false,
      total: "21.00",
      ledgerAmount: 21,
      units: 2,
      lines: [
        {
          position: 0,
          productId: "DR100",
          name: "Crocin Advance",
          batchNo: "B1",
          expiry: "2027-06",
          qty: 2,
          freeQty: 0,
          rate: "10.50",
          discount: "0.00",
          mrp: "18.00",
          gst: 0,
          amount: "21.00",
          returnedQty: 0,
          returnedFree: 0,
          onHand: 2,
        },
      ],
    },
  ],
  stats: {
    purchasesThisMonth: "21.00",
    purchaseCount: 1,
    outstanding: -11,
    returnsThisMonth: "11.00",
    returnCount: 1,
  },
};

const searches: { url: string; signal?: AbortSignal }[] = [];
const requested: string[] = [];
let purchaseMode:
  "ok" | "hang" | "error" | "empty" | "paged" | "save-fail" | "return-fail" | "validate-fail" =
  "ok";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(
  role: Session["account"]["pharmacyRole"] = "owner",
  permissions: string[] = [],
  path = "/purchases",
) {
  writeSession({ ...session, account: { ...session.account, pharmacyRole: role, permissions } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = input instanceof Request ? input.url : String(input);
      const method = input instanceof Request ? input.method : init?.method;
      requested.push(`${method ?? "GET"} ${url}`);
      if (url.includes("/export")) {
        return new Response("type,id\npurchase,PUR-001\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      if (purchaseMode === "hang" && url.includes("/pharmacy/purchases") && method !== "POST") {
        return new Promise(() => undefined);
      }
      if (purchaseMode === "error" && url.includes("/pharmacy/purchases") && method !== "POST") {
        return json({ detail: "Purchases down" }, 500);
      }
      if (purchaseMode === "validate-fail" && url.includes("/pharmacy/medicines/validate")) {
        return json({ detail: "Catalog down" }, 500);
      }
      if (purchaseMode === "return-fail" && url.includes("/returns")) {
        return json({ detail: "Return refused" }, 400);
      }
      if (
        purchaseMode === "save-fail" &&
        method === "POST" &&
        url.includes("/pharmacy/purchases") &&
        !url.includes("/returns")
      ) {
        return json({ detail: "Save refused" }, 400);
      }
      if (url.includes("/pharmacy/medicines/validate") && method === "POST") {
        const raw =
          input instanceof Request ? await input.clone().text() : String(init?.body ?? "");
        if (raw.includes("MISS")) {
          return json({
            products: [{ productId: "DR100", name: null }],
            missing: ["MISS"],
            ambiguous: ["MISS"],
          });
        }
        return json({
          products: [
            {
              productId: "DR100",
              name: "Crocin Advance",
              marketer: "GSK",
              pack: "Strip",
              mrp: "18.00",
              composition: "Paracetamol 500 mg",
              form: "Tablet",
              type: "Tablet",
            },
          ],
          missing: [],
          ambiguous: [],
        });
      }
      if (url.includes("/pharmacy/medicines/search")) {
        const signal = input instanceof Request ? input.signal : init?.signal;
        searches.push({ url, signal: signal ?? undefined });
        return new Promise((resolve, reject) => {
          const timer = setTimeout(() => resolve(json({ medicines: [] })), 5000);
          const abort = () => {
            clearTimeout(timer);
            reject(new DOMException("Aborted", "AbortError"));
          };
          if (signal?.aborted) {
            abort();
            return;
          }
          signal?.addEventListener("abort", abort, { once: true });
        });
      }
      if (url.includes("/pharmacy/purchases/")) {
        return json({ purchase: purchases.purchases[0] });
      }
      if (url.includes("/pharmacy/invoice-settings")) return json({ pharmacy: { gstin: null } });
      if (url.includes("/pharmacy/distributors")) {
        return json({
          distributors: [
            {
              id: "DST-001",
              name: "Bengaluru Pharma",
              contactPerson: null,
              phone: "9886012345",
              email: null,
              gstin: null,
              drugLicenceNumber: null,
              address: null,
              city: null,
              state: null,
              paymentTerms: "7",
              openingBalanceRupees: 0,
              outstandingRupees: 0,
              active: true,
              showInPurchases: true,
            },
          ],
        });
      }
      if (purchaseMode === "empty") return json({ purchases: [] });
      if (purchaseMode === "paged") return json({ ...purchases, page: 2, size: 10, total: 40 });
      return json(purchases);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <PageChromeProvider>
          <Header
            title="Export"
            sub=""
            rail
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
          <PurchasesPage />
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
}

describe("PurchasesPage", () => {
  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    searches.length = 0;
    requested.length = 0;
    purchaseMode = "ok";
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("shows the month cards and the entry actions", async () => {
    renderPage();
    expect(await screen.findByText("This calendar month purchases")).toBeTruthy();
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:purchases");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    expect(screen.getByText("Total outstanding payable")).toBeTruthy();
    expect(screen.getByText("This calendar month returns")).toBeTruthy();
    expect(screen.getAllByText("₹21.00").length).toBeGreaterThan(0);
    expect(screen.getByText("1 bill")).toBeTruthy();
    expect(screen.getByText("1 return")).toBeTruthy();
    fireEvent.click(screen.getByText("INV-1"));
    expect(await screen.findByRole("dialog", { name: "PUR-001 receipt" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("button", { name: "More ways to add a purchase" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "New purchase entry" }));
    expect(screen.getByRole("button", { name: "Upload CSV" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Download sample" })).toBeTruthy();
  });

  it("leaves a rejected CSV row out of the form", async () => {
    renderPage();
    await screen.findByText("This calendar month purchases");
    fireEvent.click(screen.getByRole("button", { name: "New purchase entry" }));
    const csv = `product_id,batch_no,expiry,qty,free,rate,mrp,gst
DR100,B1,2027-06,2,0,10.50,18,12
NOPE,B2,2027-06,1,0,5,10,99
`;
    fireEvent.change(screen.getByLabelText("Purchase CSV"), {
      target: { files: [new File([csv], "bill.csv", { type: "text/csv" })] },
    });
    expect(
      await screen.findByText("Row 3: Enter a recognised GST percent, such as 5, 12, or 18."),
    ).toBeTruthy();
    expect(screen.getByDisplayValue("Crocin Advance")).toBeTruthy();
    expect(screen.queryByDisplayValue("NOPE")).toBeNull();
  });

  it("debounces medicine search and aborts the previous request", async () => {
    renderPage();
    await screen.findByText("This calendar month purchases");
    fireEvent.click(screen.getByRole("button", { name: "New purchase entry" }));
    const medicine = screen.getByLabelText("Medicine line");
    vi.useFakeTimers();
    fireEvent.change(medicine, { target: { value: "cr" } });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(299);
    });
    expect(searches).toHaveLength(0);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1);
    });
    expect(searches).toHaveLength(1);
    expect(searches[0]?.url).toContain("q=cr");
    const first = searches[0]?.signal;
    fireEvent.change(medicine, { target: { value: "cro" } });
    expect(first?.aborted).toBe(true);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(299);
    });
    expect(searches).toHaveLength(1);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1);
    });
    expect(searches).toHaveLength(2);
    expect(searches[1]?.url).toContain("q=cro");
  });

  it("reopens a purchase from the URL", async () => {
    renderPage("owner", [], "/purchases?q=INV-1&from=2025-05-13&id=PUR-001");
    expect(await screen.findByLabelText("Search purchases")).toHaveProperty("value", "INV-1");
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    expect(screen.getByLabelText("From")).toHaveProperty("value", "2025-05-13");
    expect(await screen.findByRole("dialog", { name: "PUR-001 receipt" })).toBeTruthy();
  });

  it("shows return reason, recorded date, and line count without units", async () => {
    const original = purchases.purchases[0]!;
    purchases.purchases[0] = {
      ...original,
      type: "return",
      reason: "Damaged",
      recordedAt: "2026-11-12T04:00:00Z",
      units: undefined as unknown as number,
    } as typeof original;
    renderPage();
    expect(await screen.findByText("Return")).toBeTruthy();
    expect(screen.getByText("Damaged")).toBeTruthy();
    expect(screen.getAllByText("1").length).toBeGreaterThan(0);
    cleanup();
    purchases.purchases[0] = {
      ...original,
      type: "return",
      reason: null,
      recordedAt: "2026-11-01T04:00:00Z",
    } as typeof original;
    renderPage();
    expect(await screen.findByText("Return")).toBeTruthy();
    expect(screen.queryByText("Damaged")).toBeNull();
    cleanup();
    purchases.purchases[0] = { ...original, recordedAt: undefined as unknown as string };
    renderPage();
    expect(await screen.findByText("INV-1")).toBeTruthy();
    purchases.purchases[0] = original;
  });

  it("hides Create return without purchases:return", async () => {
    renderPage("staff", ["purchases:read"]);
    fireEvent.click(await screen.findByRole("button", { name: "PUR-001" }));
    expect(screen.getByRole("dialog", { name: "PUR-001 receipt" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Create return" })).toBeNull();
  });

  it("opens a return dialog with empty return quantities", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "PUR-001" }));
    fireEvent.click(screen.getByRole("button", { name: "Create return" }));
    expect(screen.getByRole("dialog", { name: "Create return" })).toBeTruthy();
    expect(screen.queryByRole("dialog", { name: "PUR-001 receipt" })).toBeNull();
    expect((screen.getByLabelText("Distributor") as HTMLInputElement).value).toBe(
      "Bengaluru Pharma",
    );
    expect((screen.getByLabelText("Invoice number") as HTMLInputElement).value).toBe("INV-1");
    expect((screen.getByLabelText("Invoice date") as HTMLInputElement).value).toBe("2026-11-01");
    expect(screen.getByRole("columnheader", { name: "Batch" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Return qty" })).toBeTruthy();
    expect(screen.getByText("B1")).toBeTruthy();
    expect(screen.getByText("2027-06")).toBeTruthy();
    expect(screen.getByText("₹10.50")).toBeTruthy();
    expect((screen.getByLabelText("Return billed Crocin Advance") as HTMLInputElement).value).toBe(
      "",
    );
    expect((screen.getByLabelText("Return free Crocin Advance") as HTMLInputElement).value).toBe(
      "",
    );
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.getByRole("dialog", { name: "PUR-001 receipt" })).toBeTruthy();
  });

  it("loads, filters, pages, and reports a failure", async () => {
    purchaseMode = "hang";
    renderPage();
    expect(screen.getByText("Loading purchases")).toBeTruthy();
    cleanup();
    purchaseMode = "error";
    renderPage("owner", [], "/purchases?distributorId=DST-9&productId=DR100");
    expect(await screen.findByRole("alert")).toHaveProperty("textContent", "Purchases down");
    expect(canOpenPurchases("owner", [])).toBe(true);
    cleanup();
    purchaseMode = "empty";
    renderPage();
    expect(await screen.findByLabelText("Search purchases")).toBeTruthy();
    expect(screen.queryByText("This calendar month purchases")).toBeNull();
    cleanup();
    purchaseMode = "paged";
    renderPage();
    expect(await screen.findByText("This calendar month purchases")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Today" }));
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:purchases");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-31" } });
    fireEvent.change(screen.getByLabelText("Search purchases"), { target: { value: "INV" } });
    fireEvent.change(await screen.findByLabelText("Page"), { target: { value: "2" } });
    fireEvent.blur(screen.getByLabelText("Page"));
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    await act(async () => {
      await Promise.resolve();
    });
    expect(
      requested.some(
        (url) => url.includes("distributorId=DST-9") || url.includes("from=2026-01-01"),
      ),
    ).toBe(true);
  });

  it("opens a new bill from the query, saves it, and keeps a failed save", async () => {
    renderPage("owner", [], "/purchases?new=1");
    expect(await screen.findByRole("dialog", { name: "New purchase entry" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search purchases"), { target: { value: "again" } });
    expect(screen.getByRole("dialog", { name: "New purchase entry" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog", { name: "New purchase entry" })).toBeNull();
    cleanup();

    purchaseMode = "save-fail";
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "New purchase entry" }));
    const csv = `product_id,batch_no,expiry,qty,free,rate,mrp,gst
DR100,B1,2027-06,2,0,10.50,18,12
`;
    fireEvent.change(screen.getByLabelText("Purchase CSV"), {
      target: { files: [new File([csv], "bill.csv", { type: "text/csv" })] },
    });
    expect(await screen.findByDisplayValue("Crocin Advance")).toBeTruthy();
    fireEvent.change(await screen.findByLabelText("Distributor"), { target: { value: "DST-001" } });
    fireEvent.change(screen.getByLabelText("Invoice number"), { target: { value: "BPD/1" } });
    fireEvent.change(screen.getByLabelText("Invoice date"), { target: { value: "2026-11-01" } });
    fireEvent.click(screen.getByRole("button", { name: "Save purchase" }));
    expect(await screen.findByText("Save refused")).toBeTruthy();
    cleanup();

    purchaseMode = "ok";
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "New purchase entry" }));
    fireEvent.change(screen.getByLabelText("Purchase CSV"), {
      target: { files: [new File([csv], "bill.csv", { type: "text/csv" })] },
    });
    expect(await screen.findByDisplayValue("Crocin Advance")).toBeTruthy();
    fireEvent.change(await screen.findByLabelText("Distributor"), { target: { value: "DST-001" } });
    fireEvent.change(screen.getByLabelText("Invoice number"), { target: { value: "BPD/1" } });
    fireEvent.change(screen.getByLabelText("Invoice date"), { target: { value: "2026-11-01" } });
    fireEvent.click(screen.getByRole("button", { name: "Save purchase" }));
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.queryByRole("dialog", { name: "New purchase entry" })).toBeNull();
  });

  it("leaves the form alone when the catalogue check fails or the sheet has no products", async () => {
    purchaseMode = "validate-fail";
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "New purchase entry" }));
    const csv = `product_id,batch_no,expiry,qty,free,rate,mrp,gst
DR100,B1,2027-06,2,0,10.50,18,12
`;
    fireEvent.change(screen.getByLabelText("Purchase CSV"), {
      target: { files: [new File([csv], "bill.csv", { type: "text/csv" })] },
    });
    expect(await screen.findByText("Catalog down")).toBeTruthy();
    cleanup();
    purchaseMode = "ok";
    renderPage("staff", ["purchases:read"], "/purchases?new=1");
    expect(await screen.findByText("This calendar month purchases")).toBeTruthy();
    expect(screen.queryByRole("dialog", { name: "New purchase entry" })).toBeNull();
    expect(screen.queryByRole("button", { name: "New purchase entry" })).toBeNull();
  });

  it("saves a return from the route and shows a refused return", async () => {
    purchaseMode = "return-fail";
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "PUR-001" }));
    fireEvent.click(screen.getByRole("dialog"));
    fireEvent.click(screen.getByRole("button", { name: "Create return" }));
    fireEvent.change(screen.getByLabelText("Return billed Crocin Advance"), {
      target: { value: "1" },
    });
    fireEvent.change(screen.getByLabelText("Return reason"), { target: { value: "Damaged" } });
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(await screen.findByText("Return refused")).toBeTruthy();
    cleanup();

    purchaseMode = "ok";
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/distributors")) return json({ distributors: [] });
        if (url.includes("/pharmacy/invoice-settings")) return json({ pharmacy: { gstin: null } });
        if (url.includes("/pharmacy/purchases/")) return json({ purchase: purchases.purchases[0] });
        return json(purchases);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/purchases/PUR-001"]}>
          <Routes>
            <Route path="/purchases/:id" element={<PurchasesPage />} />
            <Route path="/purchases" element={<PurchasesPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Create return" }));
    fireEvent.change(screen.getByLabelText("Return billed Crocin Advance"), {
      target: { value: "1" },
    });
    fireEvent.change(screen.getByLabelText("Return reason"), { target: { value: "Damaged" } });
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(await screen.findByRole("button", { name: "PUR-001" })).toBeTruthy();
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("closes a listed receipt and imports a sheet with a missing product", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "PUR-001" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "New purchase entry" }));
    const csv = `product_id,batch_no,expiry,qty,free,rate,mrp,gst
DR100,B1,2027-06,2,0,10.50,18,12
MISS,B2,2027-06,1,0,10,18,12
`;
    fireEvent.change(screen.getByLabelText("Purchase CSV"), {
      target: { files: [new File([csv], "bill.csv", { type: "text/csv" })] },
    });
    expect(await screen.findByText("Row 3: Product was not found")).toBeTruthy();
    expect(screen.getByDisplayValue("DR100")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Purchase CSV"), {
      target: {
        files: [new File(["product_id,batch_no,expiry,qty,free,rate,mrp,gst\n"], "empty.csv")],
      },
    });
    await waitFor(() => expect(screen.getByLabelText("Medicine line")).toBeTruthy());
  });
});
