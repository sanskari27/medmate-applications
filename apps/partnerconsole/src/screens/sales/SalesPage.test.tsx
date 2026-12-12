import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { canOpenSales } from ".";
import { SalesPage } from "./SalesPage";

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
    permissions: ["sales:read", "sales:return"],
    pinSetupRequired: false,
  },
};

const list = {
  sales: [
    {
      id: "INV-0001",
      type: "sale",
      invoiceNumber: "INV-0001",
      patientName: "Ada",
      patientPhone: "9886012345",
      payMode: "cash",
      channel: "counter",
      recordedAt: "2026-11-12T05:00:00Z",
      items: 2,
      amount: "72.00",
    },
    {
      id: "RET-001",
      type: "return",
      invoiceNumber: "INV-0001",
      patientName: "Ada",
      payMode: "credit",
      channel: "online",
      recordedAt: "2026-11-12T06:00:00Z",
      items: 1,
      amount: "24.00",
    },
    {
      id: "INV-0002",
      type: "sale",
      invoiceNumber: "INV-0002",
      patientName: "Bea",
      channel: null,
      payMode: null,
      recordedAt: "2026-11-12T07:00:00Z",
      items: 1,
      amount: "10.00",
    },
  ],
  stats: {
    salesThisMonth: "72.00",
    saleCount: 1,
    returnsThisMonth: "24.00",
    returnCount: 1,
    netThisMonth: "48.00",
  },
};

const sale = {
  sale: {
    type: "sale",
    id: "INV-0001",
    invoiceNumber: "INV-0001",
    patientName: "Ada",
    patientPhone: "9886012345",
    prescribedBy: null,
    prescriptionNumber: null,
    payMode: "cash",
    recordedAt: "2026-11-12T05:00:00Z",
    subtotal: "90.00",
    discount: "18.00",
    payable: "72.00",
    extraType: "none",
    extraValue: "0.00",
    extraAmount: "0.00",
    amount: "72.00",
    lines: [
      {
        position: 0,
        productId: "med-a",
        name: "Crocin Advance",
        composition: "Paracetamol",
        batchNo: "B1",
        expiry: "2027-06",
        qty: 2,
        returnedQty: 0,
        mrp: "30.00",
        unitPrice: "24.00",
        gst: 12,
        amount: "48.00",
      },
    ],
  },
};

const returned = {
  sale: {
    type: "return",
    id: "RET-001",
    invoiceNumber: "INV-0001",
    patientName: "Ada",
    patientPhone: "9886012345",
    prescribedBy: null,
    prescriptionNumber: null,
    payMode: null,
    recordedAt: "2026-11-12T06:00:00Z",
    subtotal: null,
    discount: null,
    payable: null,
    extraType: null,
    extraValue: null,
    extraAmount: null,
    amount: "24.00",
    lines: [
      {
        position: 0,
        productId: null,
        name: "Crocin Advance",
        composition: null,
        batchNo: "B1",
        expiry: "2027-06",
        qty: 1,
        returnedQty: null,
        mrp: null,
        unitPrice: null,
        gst: null,
        amount: "24.00",
      },
    ],
  },
};

const settings = {
  template: "classic",
  accent: "#1B3D29",
  title: "TAX INVOICE",
  prefix: "INV-",
  signatory: "Asha Rao",
  bankLine: "",
  showBank: false,
  terms: "",
  showLogo: false,
  showStamp: false,
  logo: null,
  signature: null,
  pharmacy: {
    name: "Care Pharmacy",
    address: "12 Market Road",
    phone: "+919876543210",
    email: "owner@example.com",
    gstin: "29ABCDE1234F1Z5",
    drugLicenceNo: "DL-1",
    pharmacistName: "Asha Rao",
  },
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

const requested: string[] = [];
let salesMode: "ok" | "hang" | "error" | "empty" | "return-fail" = "ok";

function renderPage(permissions: string[], path = "/") {
  writeSession({ ...session, account: { ...session.account, permissions } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      requested.push(url);
      if (salesMode === "hang") return new Promise(() => undefined);
      if (salesMode === "error") return json({ detail: "Sales down" }, 500);
      if (salesMode === "empty") return json({ sales: [] });
      if (salesMode === "return-fail" && url.includes("/returns")) {
        return json({ detail: "Return refused" }, 400);
      }
      if (url.includes("/pharmacy/sales/RET-001")) return json(returned);
      if (url.includes("/pharmacy/sales/INV-0001")) return json(sale);
      if (url.includes("/pharmacy/sales")) {
        const parsed = new URL(url, "http://localhost");
        const q = (parsed.searchParams.get("q") ?? "").toLowerCase();
        const type = parsed.searchParams.get("type") ?? "";
        const channel = parsed.searchParams.get("channel") ?? "";
        const sales = list.sales.filter((row) => {
          if (type && row.type !== type) return false;
          if (channel && row.channel !== channel) return false;
          if (!q) return true;
          return [row.id, row.invoiceNumber, row.patientName, row.type]
            .join(" ")
            .toLowerCase()
            .includes(q);
        });
        return json({
          ...list,
          sales,
          page: Number(parsed.searchParams.get("page") ?? 1),
          size: 25,
          total: q || type || channel ? sales.length : 50,
        });
      }
      if (url.includes("/pharmacy/invoice-settings")) return json(settings);
      return json({ detail: "Not found" }, 404);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <SalesPage />
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  requested.length = 0;
  salesMode = "ok";
});

describe("SalesPage", () => {
  it("shows the month cards and opens the invoice paper", async () => {
    renderPage(["sales:read", "sales:return"]);
    expect(await screen.findByText("Sales this month")).toBeTruthy();
    expect(screen.getByText("Returns this month")).toBeTruthy();
    expect(screen.getByText("Net this month")).toBeTruthy();
    expect(screen.getByText("Sales minus returns")).toBeTruthy();
    expect(screen.getAllByText("Counter").some((node) => node.tagName !== "OPTION")).toBe(true);
    expect(screen.getAllByText("Online").some((node) => node.tagName !== "OPTION")).toBe(true);
    const invoices = screen.getAllByRole("button", { name: "INV-0001" });
    fireEvent.click(invoices[0]!);
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Return" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Print" })).toBeTruthy();
  });

  it("opens with the patient number already in the search", async () => {
    renderPage(["sales:read"], "/sales?q=9886012345&from=2025-05-13&to=2025-05-13");
    expect(await screen.findByLabelText("Search sales")).toHaveProperty("value", "9886012345");
    expect(screen.getByLabelText("From")).toHaveProperty("value", "2025-05-13");
    expect(screen.getByLabelText("To")).toHaveProperty("value", "2025-05-13");
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-02" } });
    await waitFor(() => {
      expect(
        requested.some((url) => url.includes("q=9886012345") && url.includes("from=2025-05-13")),
      ).toBe(true);
    });
  });

  it("hides Return without sales:return", async () => {
    renderPage(["sales:read"]);
    const invoices = await screen.findAllByRole("button", { name: "INV-0001" });
    fireEvent.click(invoices[0]!);
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Return" })).toBeNull();
  });

  it("asks the server to filter and leaves the month cards", async () => {
    renderPage(["sales:read"]);
    expect(await screen.findByRole("button", { name: "RET-001" })).toBeTruthy();
    fireEvent.change(screen.getByRole("textbox", { name: "Search sales" }), {
      target: { value: "nobody" },
    });
    expect(await screen.findByText("No sales match your search.")).toBeTruthy();
    expect(screen.getByText("Sales this month")).toBeTruthy();
    expect(screen.getByText("₹72.00")).toBeTruthy();
    await waitFor(() => {
      expect(requested.some((url) => url.includes("q=nobody") && url.includes("page=1"))).toBe(
        true,
      );
    });
  });

  it("asks the server to filter by channel", async () => {
    renderPage(["sales:read"]);
    expect((await screen.findAllByText("Online")).some((node) => node.tagName !== "OPTION")).toBe(
      true,
    );
    fireEvent.change(screen.getByRole("combobox", { name: "Sale channel" }), {
      target: { value: "counter" },
    });
    await waitFor(() => {
      expect(screen.queryAllByText("Online").every((node) => node.tagName === "OPTION")).toBe(true);
    });
    expect(screen.getAllByText("Counter").some((node) => node.tagName !== "OPTION")).toBe(true);
    await waitFor(() => {
      expect(
        requested.some((url) => url.includes("channel=counter") && url.includes("page=1")),
      ).toBe(true);
    });
  });

  it("jumps to a page from the page field", async () => {
    renderPage(["sales:read"]);
    const page = await screen.findByLabelText("Page");
    fireEvent.change(page, { target: { value: "2" } });
    fireEvent.blur(page);
    await waitFor(() => {
      expect(requested.some((url) => url.includes("page=2"))).toBe(true);
    });
  });

  it("opens a return summary without print", async () => {
    renderPage(["sales:read"]);
    const returns = await screen.findAllByRole("button", { name: "RET-001" });
    fireEvent.click(returns[0]!);
    expect(await screen.findByRole("dialog", { name: "Return summary" })).toBeTruthy();
    expect(screen.getAllByText("RET-001").length).toBeGreaterThan(0);
    expect(screen.queryByRole("button", { name: "Print" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog", { name: "Return summary" })).toBeNull();
  });

  it("filters type and channel, and shows an empty register", async () => {
    salesMode = "hang";
    renderPage(["sales:read"]);
    expect(screen.getByText("Loading sales")).toBeTruthy();
    cleanup();
    salesMode = "error";
    renderPage(["sales:read"]);
    expect(await screen.findByRole("alert")).toHaveProperty("textContent", "Sales down");
    expect(canOpenSales("staff", ["sales:read"])).toBe(true);
    cleanup();
    salesMode = "empty";
    renderPage(["sales:read"]);
    expect(await screen.findByText("No sales yet.")).toBeTruthy();
    cleanup();
    salesMode = "ok";
    renderPage(["sales:read"]);
    expect(await screen.findByRole("link", { name: "+91 98860 12345" })).toBeTruthy();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    fireEvent.change(screen.getByRole("combobox", { name: "Sale type" }), {
      target: { value: "return" },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Sale type" }), {
      target: { value: "sale" },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Sale type" }), {
      target: { value: "" },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Sale channel" }), {
      target: { value: "online" },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Sale channel" }), {
      target: { value: "" },
    });
    const returns = await screen.findAllByRole("button", { name: "INV-0001" });
    fireEvent.click(returns[1]!);
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
  });

  it("saves a return and keeps the dialog when the save is refused", async () => {
    const print = vi.spyOn(window, "print").mockImplementation(() => undefined);
    renderPage(["sales:read", "sales:return"]);
    fireEvent.click((await screen.findAllByRole("button", { name: "INV-0001" }))[0]!);
    const dialog = await screen.findByRole("dialog", { name: "Invoice" });
    fireEvent.keyDown(window, { key: "Escape" });
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click((await screen.findAllByRole("button", { name: "INV-0001" }))[0]!);
    fireEvent.click(await screen.findByRole("button", { name: "Print" }));
    expect(print).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Return" }));
    fireEvent.change(screen.getByLabelText("Return Crocin Advance"), { target: { value: "1" } });
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(await screen.findByRole("button", { name: "RET-001" })).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    print.mockRestore();
    void dialog;
  });

  it("shows the return error and leaves a routed invoice", async () => {
    salesMode = "return-fail";
    renderPage(["sales:read", "sales:return"]);
    fireEvent.click((await screen.findAllByRole("button", { name: "INV-0001" }))[0]!);
    fireEvent.click(await screen.findByRole("button", { name: "Return" }));
    fireEvent.click(screen.getByRole("dialog"));
    fireEvent.change(screen.getByLabelText("Return Crocin Advance"), { target: { value: "9" } });
    expect(screen.getByText("Return qty is more than sold")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Return Crocin Advance"), { target: { value: "1" } });
    fireEvent.click(screen.getByRole("button", { name: "Save return" }));
    expect(await screen.findByText("Return refused")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.getByRole("dialog", { name: "Invoice" })).toBeTruthy();
    cleanup();

    salesMode = "ok";
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["sales:read", "sales:return"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/sales/INV-0001")) return json(sale);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json(list);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/sales/INV-0001"]}>
          <Routes>
            <Route path="/sales/:id" element={<SalesPage />} />
            <Route path="/sales" element={<SalesPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(await screen.findByRole("button", { name: "RET-001" })).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
  });
});
