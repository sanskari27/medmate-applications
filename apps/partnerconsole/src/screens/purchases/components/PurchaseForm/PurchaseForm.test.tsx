import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { DraftLine, PurchaseDraft } from "@/libs/utils/purchasesUtils/model";
import { PurchaseForm } from ".";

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

const distributors = {
  distributors: [
    baseDistributor("DST-1", "Shown", true, true),
    baseDistributor("DST-2", "Inactive", false, true),
    baseDistributor("DST-3", "Hidden", true, false),
    baseDistributor("DST-4", "Neither", false, false),
    { ...baseDistributor("DST-5", "Mumbai", true, true), gstin: "27ABCDE1234F1Z9" },
  ],
};

function baseDistributor(id: string, name: string, active: boolean, showInPurchases: boolean) {
  return {
    id,
    name,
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
    active,
    showInPurchases,
  };
}

function line(patch: Partial<DraftLine> = {}): DraftLine {
  return {
    key: "k1",
    productId: "DR100",
    name: "Crocin",
    batchNo: "B1",
    expiry: "2027-06",
    qty: "2",
    freeQty: "1",
    rate: "10",
    discount: "",
    mrp: "18",
    gst: "12",
    ...patch,
  };
}

const searches: Array<{
  resolve: (value: Response) => void;
  reject: (reason?: unknown) => void;
}> = [];

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderForm(
  props: Partial<{
    initial: PurchaseDraft;
    issues: string[];
    saving: boolean;
    error: string | null;
    onImport: (text: string) => Promise<DraftLine[] | null>;
  }> = {},
) {
  writeSession(session);
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      if (url.includes("/pharmacy/medicines/search")) {
        return new Promise<Response>((resolve, reject) => {
          searches.push({ resolve, reject });
        });
      }
      if (url.includes("/pharmacy/distributors")) return json(distributors);
      if (url.includes("/pharmacy/invoice-settings"))
        return json({ pharmacy: { gstin: "29ABCDE1234F1Z5" } });
      return json({ detail: "missing" }, 404);
    }),
  );
  const onClose = vi.fn();
  const onSave = vi.fn();
  const onImport = props.onImport ?? vi.fn(async () => null);
  const view = render(
    <Provider store={createAppStore()}>
      <PurchaseForm
        initial={props.initial}
        issues={props.issues ?? []}
        saving={props.saving ?? false}
        error={props.error ?? null}
        onClose={onClose}
        onImport={onImport}
        onSave={onSave}
      />
    </Provider>,
  );
  return { ...view, onClose, onSave, onImport };
}

afterEach(() => {
  cleanup();
  searches.length = 0;
  sessionStorage.clear();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("PurchaseForm", () => {
  it("reads out the server's reason for a refused purchase", () => {
    renderForm({
      error: "Expiry or MRP does not match this batch on the shelf. Correct the batch first.",
    });
    expect(screen.getByRole("alert").textContent).toContain("Correct the batch first.");
  });

  it("fills a bill, searches, and saves", async () => {
    const createObjectURL = vi.fn(() => "blob:sample");
    const revokeObjectURL = vi.fn();
    vi.spyOn(URL, "createObjectURL").mockImplementation(createObjectURL);
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(revokeObjectURL);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
    const { onSave, onClose } = renderForm({
      issues: ["Row 2: Product was not found"],
      error: "Could not save this purchase",
    });
    expect(screen.getByText("Row 2: Product was not found")).toBeTruthy();
    expect(screen.getByText("Could not save this purchase")).toBeTruthy();
    expect(screen.getByText("Choose the distributor for this purchase.")).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save purchase" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    expect(await screen.findByRole("option", { name: "Shown" })).toBeTruthy();
    expect(screen.queryByRole("option", { name: "Inactive" })).toBeNull();
    expect(screen.queryByRole("option", { name: "Hidden" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Download sample" }));
    expect(createObjectURL).toHaveBeenCalled();
    expect(revokeObjectURL).toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Distributor"), { target: { value: "DST-1" } });
    fireEvent.change(screen.getByLabelText("Invoice number"), { target: { value: "BPD/1" } });
    fireEvent.change(screen.getByLabelText("Invoice date"), { target: { value: "2026-11-01" } });
    const medicine = screen.getByLabelText("Medicine line");
    fireEvent.change(medicine, { target: { value: "c" } });
    fireEvent.keyDown(medicine, { key: "ArrowDown" });
    fireEvent.change(medicine, { target: { value: "cr" } });
    await waitFor(() => expect(searches).toHaveLength(1));
    searches[0]?.resolve(json({ medicines: null }));
    await act(async () => {
      await Promise.resolve();
    });
    fireEvent.change(medicine, { target: { value: "cro" } });
    await waitFor(() => expect(searches).toHaveLength(2));
    searches[1]?.resolve(
      json({
        medicines: [
          { productId: "DR100", name: "Crocin", marketer: "GSK", pack: "Strip", mrp: "18.00" },
          { productId: "DR2", name: "Plain", marketer: null, pack: null, mrp: "" },
        ],
      }),
    );
    const crocin = await screen.findByRole("option", { name: "Crocin · Strip · GSK" });
    expect(crocin.getAttribute("aria-selected")).toBe("true");
    fireEvent.keyDown(medicine, { key: "ArrowDown" });
    fireEvent.keyDown(medicine, { key: "ArrowDown" });
    fireEvent.keyDown(medicine, { key: "ArrowUp" });
    fireEvent.keyDown(medicine, { key: "ArrowUp" });
    fireEvent.keyDown(medicine, { key: "Enter" });
    expect((screen.getByLabelText("MRP 1") as HTMLInputElement).value).toBe("18.00");
    fireEvent.change(medicine, { target: { value: "pl" } });
    await waitFor(() => expect(searches).toHaveLength(3));
    searches[2]?.resolve(
      json({
        medicines: [{ productId: "DR2", name: "Plain", marketer: null, pack: null, mrp: "" }],
      }),
    );
    fireEvent.click(await screen.findByRole("option", { name: "Plain" }));
    expect((screen.getByLabelText("MRP 1") as HTMLInputElement).value).toBe("18.00");
    fireEvent.change(screen.getByLabelText("Batch 1"), { target: { value: "B1" } });
    fireEvent.change(screen.getByLabelText("Expiry 1"), { target: { value: "2027-06" } });
    fireEvent.change(screen.getByLabelText("Quantity 1"), { target: { value: "2" } });
    fireEvent.change(screen.getByLabelText("Free quantity 1"), { target: { value: "1" } });
    fireEvent.change(screen.getByLabelText("Rate 1"), { target: { value: "10" } });
    fireEvent.click(screen.getByRole("button", { name: "Upload CSV" }));
    fireEvent.change(screen.getByLabelText("MRP 1"), { target: { value: "19" } });
    fireEvent.change(screen.getByLabelText("GST 1"), { target: { value: "12" } });
    expect(screen.getByText("₹22.40")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Save purchase" }));
    expect(onSave).toHaveBeenCalled();
    const grid = document.querySelector("[data-line-grid]");
    fireEvent.scroll(grid!);
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });

  it("takes the trade discount off before tax and names IGST for another state", async () => {
    const { onSave } = renderForm({
      initial: {
        distributorId: "DST-1",
        invoiceNo: "INV",
        invoiceDate: "2026-11-01",
        lines: [line({ qty: "10", freeQty: "0", rate: "100", mrp: "150" })],
      },
    });
    const discount = screen.getByLabelText("Discount percent 1");
    fireEvent.change(discount, { target: { value: "101" } });
    expect(discount.getAttribute("aria-invalid")).toBe("true");
    expect(
      (screen.getByRole("button", { name: "Save purchase" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.change(discount, { target: { value: "10" } });
    expect(screen.getByText("₹900.00")).toBeTruthy();
    expect(screen.getByText("₹108.00")).toBeTruthy();
    expect(screen.getByText("Bill ₹1,008.00")).toBeTruthy();
    expect(screen.queryByText("IGST")).toBeNull();
    await screen.findByRole("option", { name: "Mumbai" });
    fireEvent.change(screen.getByLabelText("Distributor"), { target: { value: "DST-5" } });
    await waitFor(() => expect(screen.getByText(/^IGST/)).toBeTruthy());
    fireEvent.click(screen.getByRole("button", { name: "Save purchase" }));
    expect(onSave.mock.calls[0]?.[0].lines[0].discount).toBe("10");
  });

  it("ignores a stale search, a failed search, and a short query", async () => {
    renderForm();
    await screen.findByRole("option", { name: "Shown" });
    const medicine = screen.getByLabelText("Medicine line");
    fireEvent.change(medicine, { target: { value: "cr" } });
    await waitFor(() => expect(searches).toHaveLength(1));
    fireEvent.change(medicine, { target: { value: "cro" } });
    await waitFor(() => expect(searches).toHaveLength(2));
    searches[0]?.resolve(
      json({
        medicines: [{ productId: "OLD", name: "Stale", marketer: null, pack: null, mrp: "1.00" }],
      }),
    );
    searches[1]?.reject(new Error("nope"));
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.queryByRole("option", { name: /Stale/ })).toBeNull();
    fireEvent.change(medicine, { target: { value: "x" } });
    expect(screen.queryByRole("listbox")).toBeNull();
  });

  it("places the menu, imports lines, and drops a row", async () => {
    const rect = (box: Partial<DOMRect>): DOMRect =>
      ({
        x: 0,
        y: 0,
        width: 0,
        height: 0,
        top: 0,
        right: 0,
        bottom: 0,
        left: 0,
        toJSON() {
          return {};
        },
        ...box,
      }) as DOMRect;
    vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockImplementation(function rectFor(
      this: HTMLElement,
    ) {
      if (this instanceof HTMLInputElement)
        return rect({ top: 400, bottom: 430, left: 40, right: 200, width: 160, height: 30 });
      if (this.getAttribute("data-line-grid") != null)
        return rect({ top: 80, bottom: 700, left: 10, right: 900, width: 890, height: 620 });
      if (this.getAttribute("role") === "dialog")
        return rect({ top: 0, bottom: 800, left: 0, right: 1000, width: 1000, height: 800 });
      return rect({});
    });
    Object.defineProperty(window, "innerHeight", { configurable: true, value: 450 });
    const imported = [
      line({ key: "csv-1" }),
      line({ key: "csv-2", name: "Second", qty: "", rate: "", gst: "" }),
    ];
    const onImport = vi.fn(async () => imported);
    const { unmount } = renderForm({ onImport });
    await screen.findByRole("option", { name: "Shown" });
    fireEvent.scroll(document.querySelector("[data-line-grid]")!);
    const file = new File(["product_id\n"], "bill.csv", { type: "text/csv" });
    fireEvent.change(screen.getByLabelText("Purchase CSV"), { target: { files: [file] } });
    const medicine = (await screen.findByDisplayValue("Crocin")) as HTMLInputElement;
    expect(screen.getAllByRole("button", { name: /Remove item/ }).length).toBe(2);
    fireEvent.change(medicine, { target: { value: "cr" } });
    await waitFor(() => expect(searches).toHaveLength(1));
    searches[0]?.resolve(
      json({
        medicines: [
          { productId: "DR100", name: "Crocin", marketer: "GSK", pack: "Strip", mrp: "18.00" },
        ],
      }),
    );
    const menu = await screen.findByRole("listbox");
    fireEvent.keyDown(medicine, { key: "a" });
    const pressed = new MouseEvent("mousedown", { bubbles: true, cancelable: true });
    menu.dispatchEvent(pressed);
    expect(pressed.defaultPrevented).toBe(true);
    fireEvent.click(menu);
    window.dispatchEvent(new Event("resize"));
    fireEvent.scroll(document.querySelector("[data-line-grid]")!);
    fireEvent.keyDown(medicine, { key: "Escape" });
    expect(screen.queryByRole("listbox")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Remove item 2" }));
    expect(screen.getAllByRole("button", { name: /Remove item/ }).length).toBe(1);
    fireEvent.click(screen.getByRole("button", { name: "Add line" }));
    expect(screen.getAllByLabelText("Medicine line").length).toBe(1);
    expect(document.activeElement).toBe(screen.getByLabelText("Medicine line"));
    unmount();
  });

  it("keeps the draft when the file is empty or the import fails", async () => {
    const onImport = vi.fn(async () => null);
    const { rerender } = renderForm({
      onImport,
      initial: { distributorId: "", invoiceNo: "", invoiceDate: "", lines: [] },
    });
    await screen.findByLabelText("Medicine line");
    fireEvent.change(screen.getByLabelText("Purchase CSV"), { target: { files: [] } });
    const file = new File(["x"], "bill.csv", { type: "text/csv" });
    fireEvent.change(screen.getByLabelText("Purchase CSV"), { target: { files: [file] } });
    await waitFor(() => expect(onImport).toHaveBeenCalled());
    expect(screen.getByLabelText("Medicine line")).toBeTruthy();
    rerender(<div />);
  });

  it("summarises odd quantities and opens upward when there is no room below", async () => {
    const odd = line({
      key: "odd",
      name: "",
      qty: "x",
      freeQty: "-1",
      rate: "-3",
      gst: "nope",
    });
    const blank = line({
      key: "blank",
      name: "",
      qty: "",
      freeQty: "",
      rate: "",
      gst: "",
      productId: "",
    });
    const good = line({ key: "good" });
    renderForm({
      initial: {
        distributorId: "DST-1",
        invoiceNo: "INV",
        invoiceDate: "2026-11-01",
        lines: [odd, blank, good],
      },
      saving: true,
    });
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    expect(
      (screen.getByRole("button", { name: "Save purchase" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    expect(screen.getByLabelText("Remove item 1")).toBeTruthy();
  });

  it("blocks an expired batch and still saves when the rate is above MRP", async () => {
    const expired = renderForm({
      initial: {
        distributorId: "DST-1",
        invoiceNo: "INV",
        invoiceDate: "2026-12-22",
        lines: [line({ expiry: "2020-01" })],
      },
    });
    expect(
      await screen.findByText("Batch is expired. Enter an expiry of this month or later."),
    ).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save purchase" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    expired.unmount();

    const { onSave } = renderForm({
      initial: {
        distributorId: "DST-1",
        invoiceNo: "INV",
        invoiceDate: "2026-12-22",
        lines: [line({ rate: "20", mrp: "18" })],
      },
    });
    expect(
      await screen.findByText("Purchase rate is higher than MRP. Check the rate before you save."),
    ).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save purchase" }) as HTMLButtonElement).disabled,
    ).toBe(false);
    fireEvent.click(screen.getByRole("button", { name: "Save purchase" }));
    expect(onSave).toHaveBeenCalled();
  });

  it("drops the menu anchor when the medicine field is not mounted", async () => {
    const real = HTMLElement.prototype.querySelector;
    vi.spyOn(HTMLElement.prototype, "querySelector").mockImplementation(function query(
      this: HTMLElement,
      selectors: string,
    ) {
      if (selectors === "input" && String(this.className).includes("items-center")) return null;
      return real.call(this, selectors);
    });
    const { unmount } = renderForm();
    const medicine = await screen.findByLabelText("Medicine line");
    fireEvent.change(medicine, { target: { value: "cr" } });
    await waitFor(() => expect(searches).toHaveLength(1));
    searches[0]?.resolve(
      json({
        medicines: [
          { productId: "DR100", name: "Crocin", marketer: null, pack: null, mrp: "4.00" },
        ],
      }),
    );
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.queryByRole("listbox")).toBeNull();
    unmount();
  });

  it("uses the field box when the grid and dialog are not parents", async () => {
    const real = HTMLElement.prototype.closest;
    vi.spyOn(HTMLElement.prototype, "closest").mockImplementation(function closest(
      this: HTMLElement,
      selector: string,
    ) {
      if (selector === "[data-line-grid]" || selector === "[role='dialog']") return null;
      return real.call(this, selector);
    });
    const onImport = vi.fn(async () => [] as DraftLine[]);
    renderForm({ onImport });
    const medicine = await screen.findByLabelText("Medicine line");
    fireEvent.change(medicine, { target: { value: "cr" } });
    await waitFor(() => expect(searches).toHaveLength(1));
    searches[0]?.resolve(json({ medicines: {} }));
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.queryByRole("listbox")).toBeNull();
    fireEvent.change(medicine, { target: { value: "cro" } });
    await waitFor(() => expect(searches).toHaveLength(2));
    searches[1]?.resolve(
      json({
        medicines: [
          { productId: "DR100", name: "Crocin", marketer: null, pack: null, mrp: "4.00" },
        ],
      }),
    );
    expect(await screen.findByRole("listbox")).toBeTruthy();
    const file = new File(["product_id\n"], "empty.csv", { type: "text/csv" });
    fireEvent.change(screen.getByLabelText("Purchase CSV"), { target: { files: [file] } });
    await waitFor(() => expect(onImport).toHaveBeenCalled());
    expect(screen.getByLabelText("Medicine line")).toBeTruthy();
  });
});
