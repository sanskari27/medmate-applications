import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { sessionStarted } from "@/store/slices/auth";
import type { Session } from "@/libs/types";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { ProductDialog } from "./ProductDialog";

let flipPriceError = false;

vi.mock("@/libs/types/asyncState", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/libs/types/asyncState")>();
  return {
    ...actual,
    asyncView(state: Parameters<typeof actual.asyncView>[0]) {
      const view = actual.asyncView(state);
      if (flipPriceError && view.isError && String(view.error).includes("online price")) {
        let reads = 0;
        return {
          ...view,
          get isError() {
            reads += 1;
            return reads === 1;
          },
        };
      }
      return view;
    },
  };
});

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

function product(patch: Partial<InventoryProduct> = {}): InventoryProduct {
  return {
    productId: "DR1",
    name: "Crocin",
    marketer: "GSK",
    composition: "Paracetamol",
    form: "Tablet",
    pack: "10s",
    type: "Drug",
    reorderLevel: 5,
    rack: "a1",
    rackAlt: null,
    hsn: "3004",
    onlineMrp: "100.00",
    onlinePrice: "80.00",
    batches: [
      { batchNo: "", expiry: "2020-01", qty: 1, rate: "4", mrp: "10", gst: 12 },
      { batchNo: "B2", expiry: "2027-02", qty: 2, rate: "4", mrp: "10" },
      { batchNo: "B3", expiry: "2030-06", qty: 0, rate: "4", mrp: "10" },
    ],
    ...patch,
  };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderDialog(
  value: InventoryProduct | null,
  options?: {
    role?: Session["account"]["pharmacyRole"];
    fail?: boolean;
    holdPurchases?: boolean;
    permissions?: Session["account"]["permissions"] | null;
  },
) {
  const store = createAppStore();
  store.dispatch(
    sessionStarted({
      session: {
        ...session,
        account: {
          ...session.account,
          pharmacyRole: options?.role ?? "owner",
          permissions: (options?.permissions === undefined
            ? session.account.permissions
            : options.permissions) as Session["account"]["permissions"],
        },
      },
      pinReset: false,
    }),
  );
  let release: () => void = () => undefined;
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (options?.fail) return json({}, 500);
      if (url.includes("/pharmacy/purchases")) {
        if (options?.holdPurchases) await held;
        return json({
          purchases: [
            {
              id: "PUR-1",
              type: "return",
              invoiceNo: "",
              invoiceDate: "",
              total: "10",
              distributorName: "City Wholesale",
            },
            {
              id: "PUR-2",
              type: "purchase",
              invoiceNo: "INV-2",
              invoiceDate: "2026-11-01",
              total: "10",
            },
          ],
          stats: { count: 1, taxable: "0", gst: "0", total: "10" },
          page: 1,
          size: 25,
          total: 30,
        });
      }
      return json({});
    }),
  );
  const onClose = vi.fn();
  const onLocationSaved = vi.fn();
  render(
    <Provider store={store}>
      <MemoryRouter>
        <Routes>
          <Route
            path="*"
            element={
              <ProductDialog product={value} onClose={onClose} onLocationSaved={onLocationSaved} />
            }
          />
          <Route path="/purchases/:id" element={<p>Purchase open</p>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
  return { onClose, onLocationSaved, release };
}

afterEach(() => {
  flipPriceError = false;
  cleanup();
  vi.unstubAllGlobals();
});

describe("ProductDialog", () => {
  it("renders nothing without a product", () => {
    renderDialog(null);
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("shows the product code as a barcode over the name and prints that label alone", () => {
    const print = vi.spyOn(window, "print").mockImplementation(() => undefined);
    renderDialog(product({ productId: "DRS091817" }));
    fireEvent.click(screen.getByRole("button", { name: "Print label" }));
    expect(print).toHaveBeenCalledOnce();
    const label = document.querySelector("body > .product-label-print") as HTMLElement;
    const barcode = label.querySelector("svg") as SVGElement;
    expect(barcode.getAttribute("aria-label")).toBe("Barcode DRS091817");
    // 154 modules of 0.25 mm: whole printer dots, inside a 48 mm print head.
    expect(barcode.style.width).toBe("38.5mm");
    expect(label.textContent).toMatch(/DRS091817Crocin$/);
    print.mockRestore();
  });

  it.each(["दवा-1", "DRS-0918-17-XL"])("does not offer a label for the code %s", (productId) => {
    renderDialog(product({ productId }));
    expect(screen.getByText(/a barcode cannot hold/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Print label" })).toBeNull();
  });

  it("saves hsn, location, and price, then opens a purchase", async () => {
    const { onClose, onLocationSaved, release } = renderDialog(
      product({ looselySellable: true, unitsPerPack: 10, sellLoose: true }),
      { holdPurchases: true },
    );
    expect(screen.getByText("Low stock — at or under reorder")).toBeTruthy();
    expect(screen.getByText("GSK")).toBeTruthy();
    expect(screen.getByText("GSK · Tablet · 10s")).toBeTruthy();
    expect(screen.getByRole("switch", { name: "Sell loose" })).toBeTruthy();
    expect(screen.getByRole("switch", { name: "Online Sellable" })).toBeTruthy();
    expect(screen.getByText("Packaging type")).toBeTruthy();
    expect(screen.getByText("Units per pack 10")).toBeTruthy();
    fireEvent.click(screen.getByRole("switch", { name: "Sell loose" }));
    fireEvent.click(screen.getByRole("switch", { name: "Online Sellable" }));
    fireEvent.click(screen.getByRole("dialog", { name: "Crocin" }));
    expect(onClose).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText("HSN"), { target: { value: "12" } });
    fireEvent.blur(screen.getByLabelText("HSN"));
    expect(screen.getByRole("alert")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Save HSN" }));
    fireEvent.change(screen.getByLabelText("HSN"), { target: { value: "300490" } });
    fireEvent.click(screen.getByRole("button", { name: "Save HSN" }));

    fireEvent.change(screen.getByLabelText("Reorder level"), { target: { value: "2.5" } });
    fireEvent.blur(screen.getByLabelText("Reorder level"));
    expect(screen.getByRole("alert")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Reorder level"), { target: { value: "2" } });
    fireEvent.click(screen.getByRole("button", { name: "Save reorder level" }));

    fireEvent.change(screen.getByLabelText("Rack location"), { target: { value: "b2" } });
    fireEvent.change(screen.getByLabelText("2nd slot"), { target: { value: "c3" } });
    fireEvent.click(screen.getByRole("button", { name: "Save location" }));
    await vi.waitFor(() => expect(onLocationSaved).toHaveBeenCalled());

    fireEvent.change(screen.getByPlaceholderText("120.00"), { target: { value: "bad" } });
    fireEvent.blur(screen.getByPlaceholderText("120.00"));
    fireEvent.submit(screen.getByRole("form", { name: "Set online price" }));
    expect(screen.getByText("Enter a valid online MRP in rupees.")).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("120.00"), { target: { value: "90.00" } });
    fireEvent.change(screen.getByPlaceholderText("99.00"), { target: { value: "100.00" } });
    fireEvent.submit(screen.getByRole("form", { name: "Set online price" }));
    expect(
      screen.getByText("Online price cannot be higher than online MRP. Enter MRP or less."),
    ).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("99.00"), { target: { value: "80.00" } });
    fireEvent.blur(screen.getByPlaceholderText("99.00"));
    fireEvent.click(screen.getByRole("button", { name: "Save online price" }));
    fireEvent.click(screen.getByRole("button", { name: "Clear online price" }));

    fireEvent.click(screen.getByRole("button", { name: "Batches" }));
    expect(screen.getByText("Loading purchases")).toBeTruthy();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    release();
    expect(await screen.findByText("PUR-1")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    fireEvent.click(screen.getByRole("button", { name: "Details" }));
    fireEvent.click(screen.getAllByRole("button", { name: "Close" })[0]!);
    expect(onClose).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Batches" }));
    fireEvent.click(await screen.findByRole("button", { name: "PUR-1" }));
    expect(screen.getByText("Purchase open")).toBeTruthy();
  });

  it("shows stock badges and a read-only price", () => {
    renderDialog(
      product({
        batches: [],
        reorderLevel: 0,
        onlineMrp: null,
        onlinePrice: null,
        hsn: null,
        composition: null,
        form: null,
        pack: null,
        type: null,
        marketer: null,
      }),
      { role: "staff", permissions: null },
    );
    expect(screen.getByText("Out of stock — reorder now")).toBeTruthy();
    expect(screen.getByText("Reorder level")).toBeTruthy();
    expect(screen.queryByLabelText("Reorder level")).toBeNull();
    expect(screen.queryByRole("button", { name: "Save reorder level" })).toBeNull();
    expect(screen.getByText("Not listed online")).toBeTruthy();
    expect(
      screen.getByText("The catalog does not allow loose selling for this product."),
    ).toBeTruthy();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    cleanup();
    renderDialog(product({ looselySellable: true, unitsPerPack: null, sellLoose: false }));
    expect(
      screen.getByText("Pack size is missing, so this product cannot be sold loose."),
    ).toBeTruthy();
    cleanup();
    renderDialog(
      product({
        batches: [{ batchNo: "B", expiry: "2030-01", qty: 20, rate: "1", mrp: "2" }],
        reorderLevel: 1,
      }),
      { role: "staff" },
    );
    cleanup();
    renderDialog(
      product({
        batches: [{ batchNo: "B", expiry: "2030-01", qty: 20, rate: "1", mrp: "2" }],
        reorderLevel: 1,
      }),
      { role: "staff" },
    );
    expect(screen.queryByText(/stock —/)).toBeNull();
    expect(screen.getByText(/MRP/)).toBeTruthy();
    cleanup();
    renderDialog(product({ onlineMrp: null, onlinePrice: null, batches: [], reorderLevel: 0 }));
    expect(screen.queryByRole("button", { name: "Clear online price" })).toBeNull();
    expect(screen.getByRole("button", { name: "Save online price" })).toBeTruthy();
  });

  it("shows save failures", async () => {
    renderDialog(
      product({
        rack: null,
        rackAlt: "x",
        hsn: null,
        marketer: null,
        batches: [],
        looselySellable: true,
        unitsPerPack: 10,
        sellLoose: false,
      }),
      {
        fail: true,
      },
    );
    fireEvent.click(screen.getByRole("switch", { name: "Sell loose" }));
    expect(await screen.findByText("Could not update sell loose")).toBeTruthy();
    fireEvent.click(screen.getByRole("switch", { name: "Online Sellable" }));
    expect(await screen.findByText("Could not update online sellable")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("HSN"), { target: { value: "3004" } });
    fireEvent.click(screen.getByRole("button", { name: "Save HSN" }));
    expect(await screen.findByText("Could not save the HSN")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Reorder level"), { target: { value: "2" } });
    fireEvent.click(screen.getByRole("button", { name: "Save reorder level" }));
    expect(await screen.findByText("Could not save the reorder level")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Rack location"), { target: { value: "Z" } });
    fireEvent.click(screen.getByRole("button", { name: "Save location" }));
    expect(await screen.findByText("Could not set the location")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Clear online price" }));
    expect(await screen.findByText("Could not save the online price")).toBeTruthy();
    flipPriceError = true;
    fireEvent.change(screen.getByLabelText("Online price"), { target: { value: "1.00" } });
    expect(screen.getByText("Could not save the online price")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Batches" }));
    expect(await screen.findByText("No purchases recorded.")).toBeTruthy();
    expect(screen.getByText("No stock.")).toBeTruthy();
  });

  it("swallows a price save that rejects", async () => {
    const store = createAppStore();
    store.dispatch(sessionStarted({ session, pinReset: false }));
    const original = store.dispatch.bind(store);
    vi.spyOn(store, "dispatch").mockImplementation(((action: unknown) => {
      if (typeof action === "function") return Promise.reject(new Error("no"));
      return original(action as never);
    }) as typeof store.dispatch);
    render(
      <Provider store={store}>
        <MemoryRouter>
          <ProductDialog
            product={product({ looselySellable: true, unitsPerPack: 10, sellLoose: true })}
            onClose={() => undefined}
          />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.change(screen.getByLabelText("HSN"), { target: { value: "300490" } });
    fireEvent.click(screen.getByRole("button", { name: "Save HSN" }));
    fireEvent.change(screen.getByLabelText("Reorder level"), { target: { value: "2" } });
    fireEvent.click(screen.getByRole("button", { name: "Save reorder level" }));
    fireEvent.click(screen.getByRole("switch", { name: "Sell loose" }));
    fireEvent.click(screen.getByRole("switch", { name: "Online Sellable" }));
    fireEvent.submit(screen.getByRole("form", { name: "Set online price" }));
    fireEvent.click(screen.getByRole("button", { name: "Clear online price" }));
    const save = screen.getByRole("button", { name: "Save HSN" });
    fireEvent.change(screen.getByLabelText("HSN"), { target: { value: "12" } });
    const key = Object.keys(save).find((name) => name.startsWith("__reactProps"));
    (save as unknown as Record<string, { onClick?: () => void }>)[key ?? ""]?.onClick?.();
    fireEvent.change(screen.getByLabelText("Reorder level"), { target: { value: "x" } });
    const saveReorder = screen.getByRole("button", { name: "Save reorder level" });
    const reorderKey = Object.keys(saveReorder).find((name) => name.startsWith("__reactProps"));
    (saveReorder as unknown as Record<string, { onClick?: () => void }>)[
      reorderKey ?? ""
    ]?.onClick?.();
    expect(screen.getByRole("dialog", { name: "Crocin" })).toBeTruthy();
  });
});
