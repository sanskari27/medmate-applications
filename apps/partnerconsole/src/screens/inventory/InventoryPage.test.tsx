import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { canOpenInventory } from ".";
import { InventoryPage } from "./InventoryPage";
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
    pharmacyRole: "staff",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: ["inventory:read"],
    pinSetupRequired: false,
  },
};

const longComposition = "Paracetamol 500 mg, Phenylephrine hydrochloride 10 mg, extra";

const inventory: { products: InventoryProduct[] } = {
  products: [
    {
      productId: "DR100",
      name: "Crocin Advance",
      marketer: "GSK",
      composition: longComposition,
      form: "Tablet",
      pack: "Strip",
      type: "Tablet",
      reorderLevel: 20,
      rack: "A3-12",
      rackAlt: "C2",
      looselySellable: true,
      sellLoose: true,
      unitsPerPack: 10,
      packagingType: "Strip",
      qtyAmount: "10",
      qtyUnit: "count",
      batches: [
        { batchNo: "B1", expiry: "2027-03", qty: 5, rate: "10.00", mrp: "18.00" },
        { batchNo: "OLD", expiry: "2026-01", qty: 0, rate: "10.00", mrp: "18.00" },
      ],
    },
    {
      productId: "DR80",
      name: "Bulk Drops",
      marketer: "Cipla",
      composition: "Sodium chloride",
      form: "Drops",
      pack: "Bottle",
      type: "Drops",
      reorderLevel: 10,
      rack: null,
      rackAlt: null,
      batches: [{ batchNo: "B2", expiry: "2027-06", qty: 80, rate: "10.00", mrp: "15.00" }],
    },
    {
      productId: "DR4",
      name: "Costly Strip",
      marketer: "Abbott",
      composition: "Atorvastatin",
      form: "Tablet",
      pack: "Strip",
      type: "Tablet",
      reorderLevel: 20,
      rack: null,
      rackAlt: null,
      batches: [{ batchNo: "B3", expiry: "2027-08", qty: 4, rate: "300.00", mrp: "400.00" }],
    },
    {
      productId: "DR0",
      name: "Empty Bottle",
      marketer: "None",
      composition: "",
      form: "Bottle",
      pack: "1",
      type: "Device",
      reorderLevel: 20,
      rack: null,
      rackAlt: null,
      batches: [],
    },
  ],
};

const locationCalls: { method: string; body: string }[] = [];
const onlineCalls: { method: string; body: string }[] = [];
const requested: string[] = [];
let inventoryMode: "ok" | "hang" | "error" | "empty" | "summary" | "export" = "ok";

function Location() {
  const location = useLocation();
  return <span data-testid="loc">{`${location.pathname}${location.search}`}</span>;
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(permissions: string[] = ["inventory:read"], path = "/") {
  writeSession({ ...session, account: { ...session.account, permissions } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const request = input instanceof Request ? input : new Request(input, init);
      requested.push(request.url);
      if (request.url.includes("/export")) {
        return new Response("Product,Type\nCrocin Advance,Tablet\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      if (inventoryMode === "hang") return new Promise(() => undefined);
      if (inventoryMode === "error") return json({ detail: "Inventory down" }, 500);
      if (inventoryMode === "empty") return json({ products: [] });
      if (inventoryMode === "summary" || inventoryMode === "export") {
        const parsed = new URL(request.url, "http://localhost");
        const expired = {
          ...inventory.products[0],
          productId: "OLD1",
          name: "Expired Drops",
          marketer: null,
          composition: null,
          type: null,
          batches: [{ batchNo: "OLD", expiry: "2026-01", qty: 1, rate: "4.00", mrp: "8.00" }],
        };
        if (parsed.searchParams.get("size") === "100") {
          const page = parsed.searchParams.get("page");
          if (page === "1") {
            const filter = parsed.searchParams.get("filter");
            return json({
              products: [inventory.products[0]],
              ...(filter ? { total: 5 } : {}),
            });
          }
          return json({ products: [], total: 5 });
        }
        const q = (parsed.searchParams.get("q") ?? "").toLowerCase();
        let products = [inventory.products[0], expired];
        if (q) {
          products = products.filter((product) => product.name.toLowerCase().includes(q));
        }
        return json({
          products,
          summary: {
            skuCount: 2,
            unitCount: 6,
            cost: "nope",
            retail: "12.50",
            lowCount: 1,
            outCount: 1,
            expiringCount: 1,
            expiringCost: "1.25",
          },
          page: 1,
          size: 25,
          total: 2,
        });
      }
      if (request.url.includes("/location")) {
        locationCalls.push({ method: request.method, body: await request.clone().text() });
        return json({ product: inventory.products[0] });
      }
      if (request.url.includes("/online-price")) {
        onlineCalls.push({
          method: request.method,
          body: request.method === "DELETE" ? "" : await request.clone().text(),
        });
        return json({ product: inventory.products[0] });
      }
      if (request.url.includes("/pharmacy/purchases")) {
        return json({
          purchases: [
            {
              id: "PUR-1",
              type: "purchase",
              invoiceNo: "INV-9",
              invoiceDate: "2026-11-01",
              total: "120.00",
            },
          ],
          stats: {},
        });
      }
      return json({
        ...inventory,
        total: 50,
        products: inventory.products.filter((product) => {
          const parsed = new URL(request.url);
          const q = (parsed.searchParams.get("q") ?? "").toLowerCase();
          const selected = parsed.searchParams.get("filter") ?? "";
          const onHand = product.batches.reduce((sum, batch) => sum + batch.qty, 0);
          if (q) {
            const haystack =
              `${product.name} ${product.composition} ${product.rack ?? ""} ${product.batches.map((batch) => batch.batchNo).join(" ")}`.toLowerCase();
            if (!haystack.includes(q)) return false;
          }
          if (selected === "low") return onHand <= product.reorderLevel;
          if (selected === "out") return onHand === 0;
          return true;
        }),
      });
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <PageChromeProvider>
          <Header
            title="Inventory"
            sub=""
            rail
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
          <InventoryPage />
        </PageChromeProvider>
        <Location />
      </MemoryRouter>
    </Provider>,
  );
}

describe("InventoryPage", () => {
  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    locationCalls.length = 0;
    onlineCalls.length = 0;
    requested.length = 0;
    inventoryMode = "ok";
    vi.unstubAllGlobals();
    const crocin = inventory.products[0]!;
    const drops = inventory.products[1]!;
    const costly = inventory.products[2]!;
    const empty = inventory.products[3]!;
    delete crocin.prescriptionRequired;
    crocin.batches = [
      { batchNo: "B1", expiry: "2027-03", qty: 5, rate: "10.00", mrp: "18.00" },
      { batchNo: "OLD", expiry: "2026-01", qty: 0, rate: "10.00", mrp: "18.00" },
    ];
    delete drops.onlineSellable;
    delete drops.onlineMrp;
    delete drops.onlinePrice;
    costly.form = "Tablet";
    costly.pack = "Strip";
    costly.marketer = "Abbott";
    costly.composition = "Atorvastatin";
    delete costly.qtyAmount;
    delete costly.qtyUnit;
    empty.form = "Bottle";
    empty.pack = "1";
    empty.marketer = "None";
    empty.composition = "";
    delete empty.qtyAmount;
    delete empty.qtyUnit;
  });

  it("shows the stock cards, filters, and batches", async () => {
    renderPage();
    expect(await screen.findByText("Total SKUs")).toBeTruthy();
    expect(screen.getByText("Stock value at cost")).toBeTruthy();
    expect(screen.getByText("Retail value at MRP")).toBeTruthy();
    expect(screen.getByText("Low and out of stock")).toBeTruthy();
    expect(screen.getByText("Expiring within 4 months")).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Sell loose" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Online Sellable" })).toBeTruthy();
    expect(
      (
        screen.getByRole("switch", {
          name: "Online Sellable for Crocin Advance",
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
    expect(
      (screen.getByRole("switch", { name: "Sell loose for Crocin Advance" }) as HTMLButtonElement)
        .disabled,
    ).toBe(true);
    expect(screen.getByRole("button", { name: "All" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Low stock" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Out of stock" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Expiring" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Export CSV" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(screen.getByText(`Tablet · Strip · ${longComposition.slice(0, 50)} · GSK`)).toBeTruthy();
    expect(screen.queryByText(longComposition)).toBeNull();

    fireEvent.change(screen.getByLabelText("Search inventory"), {
      target: { value: "extra" },
    });
    expect((await screen.findByText("Crocin Advance")).className).toContain("whitespace-normal");
    await waitFor(() => {
      expect(screen.queryByText("Bulk Drops")).toBeNull();
    });
    fireEvent.change(screen.getByLabelText("Search inventory"), { target: { value: "" } });

    fireEvent.click(screen.getByRole("button", { name: "Low stock" }));
    await waitFor(() => {
      expect(requested.some((url) => url.includes("filter=low") && !url.includes("q="))).toBe(true);
    });
    expect(await screen.findByText("Crocin Advance")).toBeTruthy();
    expect(await screen.findByText("Costly Strip")).toBeTruthy();
    expect(screen.getByText("Empty Bottle")).toBeTruthy();
    await waitFor(() => {
      expect(screen.queryByText("Bulk Drops")).toBeNull();
    });

    fireEvent.click(screen.getByRole("button", { name: "All" }));
    fireEvent.click(screen.getByText("Crocin Advance"));
    expect(screen.getByText("Reorder level")).toBeTruthy();
    expect(screen.queryByLabelText("Reorder level")).toBeNull();
    expect(screen.queryByRole("button", { name: "Save reorder level" })).toBeNull();
    expect(screen.queryByText("Purchase history")).toBeNull();
    expect(screen.queryByText("PUR-1")).toBeNull();
    expect(screen.getByText(longComposition)).toBeTruthy();
    expect(screen.getByText("Low stock — at or under reorder")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Batches" }));
    expect(await screen.findByText("PUR-1")).toBeTruthy();
    expect(screen.getByText("Purchase history")).toBeTruthy();
    expect(screen.getAllByRole("columnheader", { name: "Batch" }).length).toBeGreaterThan(0);
    expect(screen.getByRole("columnheader", { name: "Rate" })).toBeTruthy();
    expect(screen.getAllByText(/B1/).length).toBeGreaterThan(0);
    expect(screen.queryByText(/OLD/)).toBeNull();
  });

  it("opens the past stock adjustments", async () => {
    renderPage(["inventory:read"]);
    fireEvent.click(await screen.findByRole("button", { name: "Past adjustments" }));
    expect(screen.getByRole("dialog", { name: "Past stock adjustments" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("opens the stock adjustment only with inventory:adjust", async () => {
    renderPage(["inventory:read", "inventory:adjust"]);
    fireEvent.click(await screen.findByRole("button", { name: "Adjust stock" }));
    expect(screen.getByRole("dialog", { name: "Adjust stock" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    cleanup();
    renderPage(["inventory:read", "inventory:update"]);
    expect(await screen.findByText("Crocin Advance")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Adjust stock" })).toBeNull();
  });

  it("saves reorder with inventory:update and shows export with inventory:export", async () => {
    renderPage(["inventory:read", "inventory:update", "inventory:export"]);
    await screen.findByText("Total SKUs");
    expect(screen.getByRole("button", { name: "Export CSV" })).toBeTruthy();
    fireEvent.click(screen.getByRole("switch", { name: "Sell loose for Crocin Advance" }));
    fireEvent.click(screen.getByRole("switch", { name: "Online Sellable for Crocin Advance" }));
    await waitFor(() => {
      expect(requested.some((url) => url.includes("/online-sellable"))).toBe(true);
    });
    fireEvent.click(screen.getByText("Crocin Advance"));
    expect(screen.getByLabelText("Reorder level")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Reorder level"), { target: { value: "2" } });
    fireEvent.click(screen.getByRole("button", { name: "Save reorder level" }));
    await waitFor(() => {
      expect(requested.some((url) => url.includes("/pharmacy/inventory/DR100"))).toBe(true);
    });
  });

  it("shows a sell loose save failure", async () => {
    renderPage(["inventory:read", "inventory:update"]);
    await screen.findByText("Total SKUs");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not update sell loose" }, 500)),
    );
    fireEvent.click(screen.getByRole("switch", { name: "Sell loose for Crocin Advance" }));
    expect(await screen.findByText("Could not update sell loose")).toBeTruthy();
  });

  it("shows an online sellable save failure", async () => {
    renderPage(["inventory:read", "inventory:update"]);
    await screen.findByText("Total SKUs");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not update online sellable" }, 500)),
    );
    fireEvent.click(screen.getByRole("switch", { name: "Online Sellable for Crocin Advance" }));
    expect(await screen.findByText("Could not update online sellable")).toBeTruthy();
  });

  it("shows catalogue pills, quantity fallback, and extra batches", async () => {
    const crocin = inventory.products[0]!;
    const drops = inventory.products[1]!;
    const empty = inventory.products[3]!;
    crocin.prescriptionRequired = true;
    crocin.batches = [
      ...crocin.batches,
      { batchNo: "", expiry: "2027-01", qty: 1, rate: "10.00", mrp: "18.00" },
    ];
    drops.onlineSellable = false;
    drops.onlinePrice = "90.00";
    empty.form = null;
    empty.pack = null;
    empty.qtyAmount = "12";
    empty.qtyUnit = "ml";
    empty.marketer = null;
    empty.composition = "";
    const costly = inventory.products[2]!;
    costly.form = null;
    costly.pack = null;
    costly.qtyAmount = null;
    costly.qtyUnit = null;
    costly.marketer = null;
    costly.composition = "";
    renderPage();
    expect(await screen.findByText("Rx")).toBeTruthy();
    expect(screen.getByText("— · 2")).toBeTruthy();
    expect(screen.getByText("12 ml")).toBeTruthy();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Unassigned").length).toBeGreaterThan(0);
    expect(screen.queryByText("₹90.00")).toBeNull();
    delete crocin.prescriptionRequired;
    crocin.batches = crocin.batches.filter((batch) => batch.batchNo !== "");
    delete drops.onlineSellable;
    delete drops.onlinePrice;
    empty.form = "Bottle";
    empty.pack = "1";
    delete empty.qtyAmount;
    delete empty.qtyUnit;
    empty.marketer = "None";
    costly.form = "Tablet";
    costly.pack = "Strip";
    costly.marketer = "Abbott";
    costly.composition = "Atorvastatin";
  });

  it("shows the location and saves it with racks:update", async () => {
    renderPage(["inventory:read"]);
    expect(await screen.findByRole("columnheader", { name: "Location" })).toBeTruthy();
    expect(screen.getByText("A3-12 · C2")).toBeTruthy();
    fireEvent.click(screen.getByText("Crocin Advance"));
    expect(screen.getByText("Rack location")).toBeTruthy();
    expect(screen.queryByLabelText("2nd slot")).toBeNull();

    cleanup();
    renderPage(["inventory:read", "racks:update"]);
    fireEvent.click(await screen.findByText("Crocin Advance"));
    fireEvent.change(screen.getByLabelText("Rack location"), { target: { value: "c4" } });
    fireEvent.change(screen.getByLabelText("2nd slot"), { target: { value: "d1" } });
    fireEvent.click(screen.getByRole("button", { name: "Save location" }));
    await waitFor(() =>
      expect(locationCalls).toEqual([
        {
          method: "PATCH",
          body: JSON.stringify({ rack: "C4", rackAlt: "D1" }),
        },
      ]),
    );
  });

  it("shows the online column and keeps the price read-only without inventory:update", async () => {
    inventory.products[1].onlineMrp = "100.00";
    inventory.products[1].onlinePrice = "90.00";
    renderPage(["inventory:read"]);
    expect(await screen.findByRole("columnheader", { name: "Online" })).toBeTruthy();
    expect(screen.getByText("₹90.00")).toBeTruthy();
    fireEvent.click(screen.getByText("Crocin Advance"));
    expect(screen.getByText("Not listed online")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Save online price" })).toBeNull();
    delete inventory.products[1].onlineMrp;
    delete inventory.products[1].onlinePrice;
  });

  it("saves and clears an online price with inventory:update", async () => {
    inventory.products[0].onlineMrp = "120.00";
    inventory.products[0].onlinePrice = "99.00";
    renderPage(["inventory:update"]);
    fireEvent.click(await screen.findByText("Crocin Advance"));
    expect(screen.getByRole("button", { name: "Clear online price" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Online MRP"), { target: { value: "150" } });
    fireEvent.change(screen.getByLabelText("Online price"), { target: { value: "140.5" } });
    fireEvent.click(screen.getByRole("button", { name: "Save online price" }));
    await waitFor(() =>
      expect(onlineCalls[0]).toEqual({
        method: "PUT",
        body: JSON.stringify({ onlineMrp: "150.00", onlinePrice: "140.50" }),
      }),
    );
    fireEvent.click(screen.getByRole("button", { name: "Clear online price" }));
    await waitFor(() => expect(onlineCalls.some((call) => call.method === "DELETE")).toBe(true));
    delete inventory.products[0].onlineMrp;
    delete inventory.products[0].onlinePrice;
  });

  it("refuses an online price above the online MRP", async () => {
    renderPage(["inventory:update"]);
    fireEvent.click(await screen.findByText("Crocin Advance"));
    fireEvent.change(screen.getByLabelText("Online MRP"), { target: { value: "90" } });
    fireEvent.change(screen.getByLabelText("Online price"), { target: { value: "99" } });
    fireEvent.blur(screen.getByLabelText("Online price"));
    expect(screen.getByRole("alert").textContent).toBe(
      "Online price cannot be higher than online MRP. Enter MRP or less.",
    );
    expect(
      (screen.getByRole("button", { name: "Save online price" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    expect(onlineCalls).toEqual([]);
  });

  it("exports the filter, opens a purchase, and covers summary and empty states", async () => {
    inventoryMode = "hang";
    renderPage();
    expect(screen.getByText("Loading inventory")).toBeTruthy();
    cleanup();

    inventoryMode = "error";
    renderPage(["inventory:read"], "/?filter=nope");
    expect(await screen.findByRole("alert")).toHaveProperty("textContent", "Inventory down");
    expect(screen.getByText("No products match this filter.")).toBeTruthy();
    expect(canOpenInventory("staff", ["inventory:read"])).toBe(true);
    cleanup();

    inventoryMode = "empty";
    renderPage();
    expect(await screen.findByText("No products match this filter.")).toBeTruthy();
    cleanup();

    inventoryMode = "summary";
    renderPage(["inventory:read", "purchases:read", "purchases:create"]);
    expect(await screen.findByText("Expired Drops")).toBeTruthy();
    expect(screen.getByText("2026-01 · exp")).toBeTruthy();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    fireEvent.click(screen.getByText("Low and out of stock"));
    fireEvent.click(screen.getByText("Expiring within 4 months"));
    fireEvent.click(screen.getByRole("button", { name: "Expired" }));
    fireEvent.click(screen.getByRole("button", { name: "Out of stock" }));
    fireEvent.click(screen.getAllByText("A3-12 · C2")[0]!);
    expect(screen.getByText("Rack location")).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Close" })[0]!);
    expect(screen.queryByText("Rack location")).toBeNull();
    fireEvent.click(screen.getAllByText("A3-12 · C2")[0]!);
    expect(screen.getByText("Rack location")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search inventory"), { target: { value: "zzzz" } });
    await waitFor(() => expect(screen.queryByText("Rack location")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Purchase" }));
    expect(screen.getByTestId("loc").textContent).toBe("/purchases?new=1");
    cleanup();
    sessionStorage.clear();

    inventoryMode = "export";
    if (typeof URL.createObjectURL !== "function") {
      Object.defineProperty(URL, "createObjectURL", {
        configurable: true,
        writable: true,
        value: () => "blob:inventory",
      });
    }
    if (typeof URL.revokeObjectURL !== "function") {
      Object.defineProperty(URL, "revokeObjectURL", {
        configurable: true,
        writable: true,
        value: () => undefined,
      });
    }
    const create = vi.spyOn(URL, "createObjectURL").mockImplementation(() => "blob:inventory");
    const revoke = vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    renderPage(["inventory:read", "inventory:export"]);
    await screen.findByText("Total SKUs");
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(create).toHaveBeenCalled());
    expect(requested.some((url) => url.includes("/pharmacy/inventory/export"))).toBe(true);
    fireEvent.change(screen.getByLabelText("Search inventory"), { target: { value: "crocin" } });
    await waitFor(() => {
      expect(requested.some((url) => url.includes("q=crocin") && !url.includes("size=100"))).toBe(
        true,
      );
    });
    fireEvent.click(screen.getByRole("button", { name: "Low stock" }));
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() =>
      expect(
        requested.some(
          (url) => url.includes("/pharmacy/inventory/export") && url.includes("filter=low"),
        ),
      ).toBe(true),
    );
    expect(revoke).toHaveBeenCalled();
    await waitFor(() =>
      expect(
        (screen.getByRole("button", { name: "Export CSV" }) as HTMLButtonElement).disabled,
      ).toBe(false),
    );
  });

  it("prints labels for ticked products, kept while the search changes", async () => {
    renderPage();
    fireEvent.click(await screen.findByLabelText("Tick Crocin Advance"));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.change(screen.getByLabelText("Search inventory"), { target: { value: "Bulk" } });
    await waitFor(() => expect(screen.queryByLabelText("Tick Crocin Advance")).toBeNull());
    fireEvent.click(screen.getByLabelText("Tick all products on this page"));
    expect(screen.getByText("2 products ticked")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Print labels" }));
    expect((screen.getByLabelText("Copies of Crocin Advance") as HTMLInputElement).value).toBe("5");
    expect((screen.getByLabelText("Copies of Bulk Drops") as HTMLInputElement).value).toBe("80");
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    fireEvent.click(screen.getByLabelText("Tick Bulk Drops"));
    expect(screen.getByText("1 product ticked")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Clear" }));
    expect(screen.queryByText(/ticked$/)).toBeNull();
  });
});
