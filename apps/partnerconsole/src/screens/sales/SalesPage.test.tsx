import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { kolkataDay } from "@/libs/utils/dateUtils";
import { expenseRange } from "@/libs/utils/expensesUtils/model";
import { filterSales, type SaleRow } from "@/libs/utils/salesUtils/model";
import { canOpenSales } from ".";
import { SalesPage } from "./SalesPage";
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
    permissions: ["sales:read", "sales:return"],
    pinSetupRequired: false,
  },
};

const list = {
  salesThisMonth: "72.00",
  returnsThisMonth: "24.00",
  netThisMonth: "48.00",
  bills: [
    {
      type: "sale",
      number: "INV-0001",
      patientName: "Ada",
      patientPhone: "9886012345",
      tender: "cash",
      paid: "72.00",
      channel: "counter",
      soldAt: "2026-11-12T05:00:00Z",
      items: 2,
      payable: "72.00",
    },
    {
      type: "sale",
      number: "INV-0002",
      patientName: "Bea",
      patientPhone: "",
      tender: "udhaar",
      paid: "0.00",
      channel: "online",
      soldAt: "2026-11-12T06:00:00Z",
      payable: "10.00",
    },
    {
      type: "return",
      number: "RET-001",
      patientName: "Ada",
      patientPhone: "9886012345",
      tender: "return",
      tenderReference: "UTR-9",
      channel: "counter",
      soldAt: "2026-11-12T07:00:00Z",
      items: 1,
      payable: "24.00",
    },
    {
      type: "sale",
      number: "INV-H",
      patientName: "City Hospital",
      patientPhone: "9886012345",
      tender: "udhaar",
      paid: "8.00",
      channel: "hospital",
      soldAt: "2026-11-12T08:00:00Z",
      items: 1,
      payable: "18.00",
    },
    {
      type: "sale",
      number: "INV-W",
      patientName: "Walk-in",
      patientPhone: "9000000001",
      tender: "cash",
      paid: "5.00",
      channel: "counter",
      soldAt: "2026-11-12T09:00:00Z",
      items: 1,
      payable: "5.00",
    },
    {
      type: "sale",
      number: "INV-D",
      patientName: "Guest",
      patientPhone: "9999999999",
      tender: "cash",
      paid: "5.00",
      channel: "counter",
      soldAt: "2026-11-12T10:00:00Z",
      items: 1,
      payable: "5.00",
    },
  ],
};

const saleReturn = {
  saleReturn: {
    number: "RET-001",
    billNumber: "INV-0001",
    patientName: "Ada",
    patientPhone: "9886012345",
    amount: "24.00",
    lines: [
      {
        position: 0,
        billPosition: 0,
        productId: "med-a",
        name: "Crocin Advance",
        batchNo: "B1",
        qty: 1,
        amount: "24.00",
      },
    ],
  },
};

const sale = {
  bill: {
    number: "INV-0001",
    channel: "counter",
    patientName: "Ada",
    patientPhone: "9886012345",
    prescribedBy: null,
    prescriptionNumber: null,
    tender: "cash",
    soldAt: "2026-11-12T05:00:00Z",
    subtotal: "90.00",
    discount: "18.00",
    fee: "0.00",
    payable: "72.00",
    extraType: "none",
    extraValue: "0.00",
    extraAmount: "0.00",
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
let salesMode: "ok" | "hang" | "error" | "empty" | "return-fail" | "paged" = "ok";

function billsFor(url: string) {
  const params = new URL(url, "http://local").searchParams;
  const q = params.get("q") ?? "";
  const searching = q === "nobody" || url.includes("from=2026-01-01");
  const channel = params.get("channel");
  const tender = params.get("tender");
  const paid = params.get("paid");
  const bills = searching
    ? []
    : filterSales(
        list.bills.filter((row) => {
          if (channel && row.channel !== channel) return false;
          if (tender && row.tender !== tender) return false;
          const collected = Number((row as SaleRow & { paid?: string }).paid ?? row.payable);
          const due = Number(row.payable);
          if (paid === "paid" && collected < due) return false;
          if (paid === "unpaid" && collected > 0) return false;
          if (paid === "partial" && !(collected > 0 && collected < due)) return false;
          return true;
        }) as SaleRow[],
        q,
      );
  return {
    ...list,
    bills,
    page: url.includes("page=2") ? 2 : 1,
    size: 25,
    total: salesMode === "paged" ? 40 : bills.length,
  };
}

function renderPage(permissions: string[], path = "/", lockedChannel?: "hospital") {
  writeSession({ ...session, account: { ...session.account, permissions } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      requested.push(url);
      if (salesMode === "hang") return new Promise(() => undefined);
      if (salesMode === "error") return json({ detail: "Sales down" }, 500);
      if (salesMode === "empty") return json({ bills: [], page: 1, size: 25, total: 0 });
      if (salesMode === "return-fail" && url.includes("/returns")) {
        return json({ detail: "Return refused" }, 400);
      }
      if (url.includes("/pharmacy/bills/INV-0001/returns") && !url.endsWith("/returns")) {
        return json({ saleReturn: { number: "RET-001" } }, 201);
      }
      if (url.includes("/pharmacy/bills/RET-001")) return json(saleReturn);
      if (url.includes("/pharmacy/bills/INV-0001")) return json(sale);
      if (url.includes("/pharmacy/bills/export")) {
        return new Response("channel,number\ncounter,INV-0001\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      if (url.includes("/pharmacy/bills")) return json(billsFor(url));
      if (url.includes("/pharmacy/invoice-settings")) return json(settings);
      return json({ detail: "Not found" }, 404);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <SalesPage lockedChannel={lockedChannel} />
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
  it("shows the bills and opens the invoice paper", async () => {
    renderPage(["sales:read", "sales:return"]);
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    const day = kolkataDay();
    const month = expenseRange("this-month", day);
    expect(
      requested.some(
        (url) =>
          url.includes("size=25") &&
          url.includes(`from=${month.from}`) &&
          url.includes(`to=${month.to}`),
      ),
    ).toBe(true);
    expect(screen.getByRole("button", { name: "RET-001" })).toBeTruthy();
    expect(screen.getAllByText("Return").length).toBeGreaterThan(1);
    expect(screen.getByText("Walk-in")).toBeTruthy();
    expect(screen.getByText("Guest")).toBeTruthy();
    expect(screen.queryByText("+91 90000 00001")).toBeNull();
    expect(screen.queryByText("+91 99999 99999")).toBeNull();
    expect(screen.getByText(/This calendar month sales/)).toBeTruthy();
    expect(screen.getByText(/This calendar month returns/)).toBeTruthy();
    expect(screen.getByText(/This calendar month net/)).toBeTruthy();
    expect(screen.getAllByText("Udhaar").some((node) => node.tagName !== "OPTION")).toBe(true);
    expect(screen.getAllByText("Counter").some((node) => node.tagName !== "OPTION")).toBe(true);
    expect(screen.getAllByText("Online").some((node) => node.tagName !== "OPTION")).toBe(true);
    expect(screen.getByRole("button", { name: "INV-H" })).toBeTruthy();
    const invoices = screen.getAllByRole("button", { name: "INV-0001" });
    fireEvent.click(invoices[0]!.closest("tr")!);
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Return" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Print" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    fireEvent.click(screen.getByRole("button", { name: "RET-001" }));
    expect(await screen.findByRole("dialog", { name: "Return summary" })).toBeTruthy();
    expect(screen.getByText("Ada · INV-0001")).toBeTruthy();
    expect(requested.some((url) => url.includes("/pharmacy/bills/RET-001"))).toBe(true);
  });

  it("opens with the patient number already in the search", async () => {
    renderPage(["sales:read"], "/sales?q=9886012345&from=2025-05-13&to=2025-05-13");
    expect(await screen.findByLabelText("Search sales")).toHaveProperty("value", "9886012345");
    fireEvent.click(screen.getByRole("button", { name: "Sale period" }));
    expect(screen.getByLabelText("From")).toHaveProperty("value", "2025-05-13");
    expect(screen.getByLabelText("To")).toHaveProperty("value", "2025-05-13");
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-02" } });
    expect(screen.getByRole("button", { name: "Custom" })).toHaveProperty("ariaPressed", "true");
    expect(await screen.findByText("No sales match your search.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-12-31" } });
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    await waitFor(() => {
      expect(
        requested.some(
          (url) =>
            url.includes("q=9886012345") &&
            url.includes("from=2026-01-01") &&
            url.includes("size=25"),
        ),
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

  it("loads the next page from the server", async () => {
    salesMode = "paged";
    renderPage(["sales:read"]);
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    await waitFor(() => {
      expect(requested.some((url) => url.includes("page=2") && url.includes("size=25"))).toBe(true);
    });
  });

  it("asks the server to search", async () => {
    renderPage(["sales:read"]);
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    fireEvent.change(screen.getByRole("textbox", { name: "Search sales" }), {
      target: { value: "INV 0001" },
    });
    await waitFor(() => {
      expect(requested.some((url) => url.includes("q=INV+0001"))).toBe(true);
      expect(screen.queryByRole("button", { name: "INV-0002" })).toBeNull();
    });
    expect(screen.getByRole("button", { name: "INV-0001" })).toBeTruthy();
    fireEvent.change(screen.getByRole("textbox", { name: "Search sales" }), {
      target: { value: "nobody" },
    });
    expect(await screen.findByText("No sales match your search.")).toBeTruthy();
    expect(screen.getByText(/This calendar month sales/)).toBeTruthy();
    expect(screen.getByText("₹48.00")).toBeTruthy();
  });

  it("asks the server for the chosen period, payment type, and payment status", async () => {
    renderPage(["sales:read"]);
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Sale period" }).textContent).toContain("This Month");
    fireEvent.click(screen.getByRole("button", { name: "Sale period" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    expect(screen.getByRole("button", { name: "Custom" })).toHaveProperty("ariaPressed", "true");
    expect(screen.getByRole("button", { name: "This Quarter" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Previous Quarter" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Current Fiscal Year" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Previous Fiscal Year" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Last 365 Days" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Yesterday" }));
    const yesterday = expenseRange("yesterday", kolkataDay());
    await waitFor(() => {
      expect(
        requested.some(
          (url) =>
            url.includes(`from=${yesterday.from}`) &&
            url.includes(`to=${yesterday.to}`) &&
            url.includes("size=25"),
        ),
      ).toBe(true);
    });
    fireEvent.change(screen.getByLabelText("Payment Type"), { target: { value: "cash" } });
    await waitFor(() => {
      expect(requested.some((url) => url.includes("tender=cash"))).toBe(true);
    });
    expect(screen.getByRole("button", { name: "INV-0001" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "INV-0002" })).toBeNull();
    expect(screen.queryByRole("button", { name: "RET-001" })).toBeNull();
    fireEvent.change(screen.getByLabelText("Payment Type"), { target: { value: "return" } });
    await waitFor(() => {
      expect(requested.some((url) => url.includes("tender=return"))).toBe(true);
    });
    expect(await screen.findByRole("button", { name: "RET-001" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "INV-0001" })).toBeNull();
    fireEvent.change(screen.getByLabelText("Payment Type"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Payment status"), { target: { value: "paid" } });
    expect(screen.getByLabelText("Payment status")).toHaveProperty("value", "paid");
    fireEvent.change(screen.getByLabelText("Payment status"), { target: { value: "partial" } });
    expect(screen.getByLabelText("Payment status")).toHaveProperty("value", "partial");
    fireEvent.change(screen.getByLabelText("Payment status"), { target: { value: "unpaid" } });
    await waitFor(() => {
      expect(requested.some((url) => url.includes("paid=unpaid"))).toBe(true);
    });
    expect(await screen.findByRole("button", { name: "INV-0002" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "INV-0001" })).toBeNull();
    fireEvent.change(screen.getByLabelText("Payment status"), { target: { value: "" } });
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
  });

  it("filters the loaded bills by channel", async () => {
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
    fireEvent.change(screen.getByRole("combobox", { name: "Sale channel" }), {
      target: { value: "hospital" },
    });
    expect(await screen.findByRole("button", { name: "INV-H" })).toBeTruthy();
  });

  it("locks the register to hospital sales", async () => {
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:hospital-sales");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["sales:read"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        requested.push(url);
        if (url.includes("/pharmacy/bills/export")) {
          return new Response("channel,number\nhospital,INV-H\n", {
            status: 200,
            headers: { "content-type": "text/csv" },
          });
        }
        if (url.includes("/pharmacy/bills")) return json(billsFor(url));
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/"]}>
          <PageChromeProvider>
            <Header
              title="Export"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <SalesPage lockedChannel="hospital" />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("button", { name: "INV-H" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() =>
      expect(requested.some((url) => url.includes("/pharmacy/bills/export"))).toBe(true),
    );
    expect(screen.getAllByText("Hospital").length).toBeGreaterThan(0);
    expect(screen.queryByLabelText("Sale channel")).toBeNull();
    expect(screen.queryByText(/This calendar month sales/)).toBeNull();
    expect(screen.getByRole("link", { name: "+91 98860 12345" }).getAttribute("href")).toBe(
      "/hospitals?q=9886012345",
    );
  });

  it("filters channel and shows an empty register", async () => {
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
    expect(await screen.findAllByRole("link", { name: "+91 98860 12345" })).toHaveLength(3);
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    fireEvent.change(screen.getByRole("combobox", { name: "Sale channel" }), {
      target: { value: "online" },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Sale channel" }), {
      target: { value: "" },
    });
    const returns = await screen.findAllByRole("button", { name: "INV-0001" });
    fireEvent.click(returns[0]!);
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
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(requested.some((url) => url.includes("/pharmacy/bills/INV-0001/returns"))).toBe(true);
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
    expect(
      screen.getByText("Return quantity cannot be more than what was sold on this bill."),
    ).toBeTruthy();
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
        if (url.includes("/pharmacy/bills/INV-0001")) return json(sale);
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
    expect(await screen.findByRole("button", { name: "INV-0002" })).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("exports the current sales filters from the header", async () => {
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:sales");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["sales:read"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        requested.push(url);
        if (url.includes("/pharmacy/bills/export")) {
          return new Response("channel,number\ncounter,INV-0001\n", {
            status: 200,
            headers: { "content-type": "text/csv" },
          });
        }
        if (url.includes("/pharmacy/bills")) return json(billsFor(url));
        return json({ detail: "Not found" }, 404);
      }),
    );
    const day = kolkataDay();
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter
          initialEntries={[
            `/sales?q=Ada&from=${day}&to=${day}&channel=counter&tender=cash&paid=paid`,
          ]}
        >
          <PageChromeProvider>
            <Header
              title="Sales"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <SalesPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() =>
      expect(
        requested.some(
          (url) =>
            url.includes("/pharmacy/bills/export") &&
            url.includes("q=Ada") &&
            url.includes(`from=${day}`) &&
            url.includes("channel=counter") &&
            url.includes("tender=cash") &&
            url.includes("paid=paid"),
        ),
      ).toBe(true),
    );
    cleanup();
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={[`/sales?from=${day}&to=${day}`]}>
          <PageChromeProvider>
            <Header
              title="Sales"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <SalesPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("button", { name: "INV-0001" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() =>
      expect(
        requested.some(
          (url) => url.includes("/pharmacy/bills/export") && !url.includes("channel="),
        ),
      ).toBe(true),
    );
  });
});
