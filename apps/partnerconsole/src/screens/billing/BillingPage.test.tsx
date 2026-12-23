import type { Session } from "@/libs/types";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { linesReplaced, saleCleared } from "@/store/slices/billing";
import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { canOpenBilling } from ".";
import { BillingPage } from "./BillingPage";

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
    permissions: ["billing:read", "billing:create"],
    pinSetupRequired: false,
  },
};

const inventory = {
  total: 125,
  products: [
    {
      productId: "med-a",
      name: "Crocin Advance",
      marketer: "GSK",
      composition: "Paracetamol",
      form: "Tablet",
      pack: "Strip",
      type: "allopathy",
      reorderLevel: 20,
      rack: null,
      rackAlt: null,
      prescriptionRequired: false,
      sellLoose: true,
      unitsPerPack: 10 as number | undefined,
      batches: [
        {
          batchNo: "B1",
          expiry: "2027-06",
          qty: 5,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
        },
        {
          batchNo: "B2",
          expiry: "2028-06",
          qty: 0,
          rate: "10.00",
          mrp: "30.00",
          gst: 12,
          looseQty: 2,
        },
      ],
    },
  ],
};

const offers = {
  offers: [
    {
      id: "OFR-001",
      title: "Ten percent",
      code: "TEN",
      type: "pct",
      value: 10,
      scope: "all",
      target: null,
      active: true,
      itemCount: 1,
    },
  ],
  products: [],
};

const settings = {
  template: "classic",
  accent: "#1B3D29",
  title: "TAX INVOICE",
  prefix: "INV-",
  signatory: "Authorised signatory",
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

const posted = {
  bill: {
    number: "INV-0001",
    patientName: "Ada",
    patientPhone: "9886012345",
    prescribedBy: null,
    prescriptionNumber: null,
    tender: "cash",
    soldAt: "2026-11-12T05:00:00Z",
    subtotal: "30.00",
    discount: "3.00",
    payable: "27.00",
    lines: [
      {
        productId: "med-a",
        name: "Crocin Advance",
        composition: "Paracetamol",
        batchNo: "B1",
        expiry: "2027-06",
        qty: 1,
        mrp: "30.00",
        unitPrice: "27.00",
        gst: 12,
        offerId: "OFR-001",
        offerTitle: "Ten percent",
        discount: "3.00",
      },
    ],
  },
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

const requested: string[] = [];
const postedBills: string[] = [];

function renderPage(
  permissions: string[],
  stock: typeof inventory = inventory,
  role: Session["account"]["pharmacyRole"] = "staff",
) {
  writeSession({ ...session, account: { ...session.account, permissions, pharmacyRole: role } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input instanceof Request ? input.url : input);
      requested.push(url);
      const method = input instanceof Request ? input.method : (init?.method ?? "GET");
      if (url.includes("/pharmacy/bills") && method === "POST") {
        const raw =
          input instanceof Request
            ? await input.clone().text()
            : typeof init?.body === "string"
              ? init.body
              : "";
        const payload = raw ? (JSON.parse(raw) as { tender?: string }) : {};
        postedBills.push(raw);
        return json({ bill: { ...posted.bill, tender: payload.tender ?? "cash" } }, 201);
      }
      if (url.includes("/pharmacy/inventory")) return json(stock);
      if (url.includes("/pharmacy/offers")) return json(offers);
      if (url.includes("/pharmacy/invoice-settings")) return json(settings);
      if (url.includes("/pharmacy/bills/customer")) {
        return json({
          customer: {
            known: false,
            phone: "9886012345",
            name: null,
            creditLimit: "0.00",
            outstanding: "0.00",
          },
        });
      }
      return json({ detail: "Not found" }, 404);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <BillingPage />
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  localStorage.clear();
  requested.length = 0;
  postedBills.length = 0;
});

function typeQty(name: string, value = "1") {
  fireEvent.change(screen.getByLabelText(`Quantity for ${name}`), { target: { value } });
}

describe("BillingPage", () => {
  it("lists a composition match, requires a batch, and keeps UPI and Card disabled", async () => {
    renderPage(["billing:read", "billing:create"]);
    const scan = await screen.findByLabelText("Scan or search");
    expect(requested.some((url) => url.includes("/pharmacy/inventory"))).toBe(false);
    fireEvent.change(scan, { target: { value: "para" } });
    expect(await screen.findByText(/Paracetamol/)).toBeTruthy();
    await waitFor(() => {
      expect(
        requested.some(
          (url) =>
            url.includes("/pharmacy/inventory") && url.includes("size=8") && url.includes("q=para"),
        ),
      ).toBe(true);
    });
    expect(screen.getByText("1 of 125")).toBeTruthy();
    expect(screen.getByRole("link", { name: "See all in inventory" }).getAttribute("href")).toBe(
      "/inventory?q=para",
    );
    expect(screen.getByRole("listbox", { name: "Matches" }).className).toContain("absolute");
    expect(screen.getByRole("table", { name: "Cart" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Loose" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "CGST" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "SGST" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Discount" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Amount" })).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(screen.getByLabelText("Batch for Crocin Advance")).toBeTruthy();
    expect(screen.getByLabelText("Special discount for Crocin Advance")).toBeTruthy();
    const qty = screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement;
    expect(qty.value).toBe("");
    expect((screen.getByLabelText("Loose for Crocin Advance") as HTMLInputElement).value).toBe("");
    fireEvent.change(qty, { target: { value: "4" } });
    expect(qty.value).toBe("4");
    fireEvent.change(screen.getByLabelText("Loose for Crocin Advance"), {
      target: { value: "3" },
    });
    fireEvent.change(screen.getByLabelText("Loose for Crocin Advance"), {
      target: { value: "" },
    });
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B2" },
    });
    fireEvent.change(screen.getByLabelText("Loose for Crocin Advance"), {
      target: { value: "1" },
    });
    fireEvent.change(qty, { target: { value: "0" } });
    expect(qty.value).toBe("0");
    fireEvent.keyDown(qty, { key: "F3" });
    expect(document.activeElement).toBe(scan);
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    expect((screen.getByRole("radio", { name: "UPI" }) as HTMLInputElement).disabled).toBe(false);
    expect((screen.getByRole("radio", { name: "Card" }) as HTMLInputElement).disabled).toBe(false);
    expect((screen.getByRole("radio", { name: "Cash" }) as HTMLInputElement).checked).toBe(true);
  });

  it("keeps a quantity past the batch and splits the rest on request", async () => {
    const dolo = {
      total: 1,
      products: [
        {
          ...inventory.products[0],
          productId: "med-d",
          name: "Dolo 650",
          batches: [
            {
              batchNo: "UI-TODAY",
              expiry: "2027-06",
              qty: 22,
              rate: "10.00",
              mrp: "30.00",
              gst: 12,
            },
            {
              batchNo: "MLB24D0650",
              expiry: "2027-01",
              qty: 18,
              rate: "10.00",
              mrp: "30.00",
              gst: 12,
            },
          ],
        },
      ],
    };
    renderPage(["billing:read", "billing:create"], dolo as typeof inventory);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "dolo" } });
    expect(await screen.findByText(/Dolo 650/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    const qty = screen.getByLabelText("Quantity for Dolo 650") as HTMLInputElement;
    fireEvent.change(qty, { target: { value: "100" } });
    fireEvent.blur(qty);
    expect(qty.value).toBe("100");
    expect(screen.getByRole("status").textContent).toContain("Only 40 in stock");
    expect(screen.queryByRole("button", { name: "Split" })).toBeNull();
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.change(qty, { target: { value: "25" } });
    expect(qty.value).toBe("25");
    expect(screen.getByRole("status").textContent).toContain(
      "Only 18 in this batch — add 7 from UI-TODAY?",
    );
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    fireEvent.click(screen.getByRole("button", { name: "Split" }));
    const quantities = screen.getAllByLabelText("Quantity for Dolo 650") as HTMLInputElement[];
    expect(quantities.map((input) => input.value)).toEqual(["18", "7"]);
    const batches = screen.getAllByLabelText("Batch for Dolo 650") as HTMLSelectElement[];
    expect(batches.map((input) => input.value)).toEqual(["MLB24D0650", "UI-TODAY"]);
    expect(screen.getByRole("status").textContent).not.toContain("in this batch");
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      false,
    );
  });

  it("restores an in-progress sale after a refresh", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    localStorage.setItem(
      "medmate.dispensary.billing",
      JSON.stringify({
        accountId: session.account.id,
        draft: {
          lines: [
            {
              key: "med-a",
              productId: "med-a",
              batchNo: "B1",
              qty: 1,
              discountType: "none",
              discountValue: 0,
            },
          ],
          patientName: "Ada",
          patientPhone: "9886012345",
          walkIn: false,
          prescribedBy: "",
          prescriptionNumber: "",
          discountType: "none",
          discountValue: 0,
        },
      }),
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/offers")) return json(offers);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        if (url.includes("/pharmacy/bills/customer")) {
          return json({
            customer: {
              known: false,
              phone: "9886012345",
              name: null,
              creditLimit: "0.00",
              outstanding: "0.00",
            },
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByLabelText("Batch for Crocin Advance")).toBeTruthy();
    expect((screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement).value).toBe(
      "1",
    );
    expect((screen.getByLabelText("Customer name") as HTMLInputElement).value).toBe("Ada");
    expect((screen.getByLabelText("Phone") as HTMLInputElement).value).toBe("9886012345");
  });

  it("restores the draft line after leaving billing", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        requested.push(url);
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/offers")) return json(offers);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    const store = createAppStore();
    const page = (
      <Provider store={store}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>
    );
    const first = render(page);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(screen.getByLabelText("Batch for Crocin Advance")).toBeTruthy();
    const beforeLeave = requested.length;
    first.unmount();

    render(page);
    const batch = (await screen.findByLabelText("Batch for Crocin Advance")) as HTMLSelectElement;
    expect(batch.value).toBe("B1");
    const qty = screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement;
    expect(qty.value).toBe("");
    expect(screen.getByText(/Units 0/)).toBeTruthy();
    expect(
      requested
        .slice(beforeLeave)
        .some((url) => url.includes("/pharmacy/inventory") && url.includes("q=med-a")),
    ).toBe(true);
    fireEvent.change(qty, { target: { value: "1" } });
    expect(screen.getAllByText("₹30.00").length).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      false,
    );
  });

  it("clears cash and search when the sale is discarded", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/offers")) return json(offers);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    const store = createAppStore();
    render(
      <Provider store={store}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Amount Received"), { target: { value: "100" } });
    expect((screen.getByLabelText("Amount Received") as HTMLInputElement).value).toBe("100");
    store.dispatch(saleCleared());
    expect(await screen.findByLabelText("Scan or search")).toBeTruthy();
    expect((screen.getByLabelText("Scan or search") as HTMLInputElement).value).toBe("");
    expect((screen.getByLabelText("Amount Received") as HTMLInputElement).value).toBe("");
    expect(screen.queryByLabelText("Batch for Crocin Advance")).toBeNull();
  });

  it("rejects a special percent and a bill percent above the role cap", async () => {
    renderPage(["billing:read", "billing:create"]);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "percent" },
    });
    const special = screen.getByLabelText("Special value for Crocin Advance") as HTMLInputElement;
    fireEvent.change(special, { target: { value: "150" } });
    expect(screen.getByText("Staff can give up to 10% off. Enter 10 or less.")).toBeTruthy();
    expect(special.value).toBe("0");
    expect(special.getAttribute("aria-invalid")).toBe("true");
    expect(special.className).toContain("pd-shake");
    expect(screen.getByLabelText("Special discount for Crocin Advance").className).toContain(
      "pd-shake",
    );
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByRole("option", { name: /Crocin Advance/ })).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(
      screen.getByLabelText("Special value for Crocin Advance").getAttribute("aria-invalid"),
    ).toBeNull();
    fireEvent.change(screen.getByLabelText("Special value for Crocin Advance"), {
      target: { value: "100" },
    });
    expect(screen.getByText("Staff can give up to 10% off. Enter 10 or less.")).toBeTruthy();
    expect(
      (screen.getByLabelText("Special value for Crocin Advance") as HTMLInputElement).value,
    ).toBe("0");
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "percent" } });
    const percent = screen.getByLabelText("Percent") as HTMLInputElement;
    fireEvent.change(percent, { target: { value: "100" } });
    expect(
      screen.getAllByText("Staff can give up to 10% off. Enter 10 or less.").length,
    ).toBeGreaterThan(0);
    expect(percent.value).toBe("0");
    expect(percent.getAttribute("aria-invalid")).toBe("true");
    expect(screen.getByLabelText("Extra discount").className).toContain("pd-shake");
  });

  it("lets the owner discount past the staff cap and stops below cost", async () => {
    renderPage(["billing:read", "billing:create"], inventory, "owner");
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "percent" },
    });
    const special = screen.getByLabelText("Special value for Crocin Advance") as HTMLInputElement;
    fireEvent.change(special, { target: { value: "20" } });
    expect(special.value).toBe("20");
    expect(screen.queryByText("Staff can give up to 10% off. Enter 10 or less.")).toBeNull();
    fireEvent.change(special, { target: { value: "100" } });
    expect(
      screen.getByText(
        "This discount would bring the selling price below cost. Enter a smaller amount.",
      ),
    ).toBeTruthy();
    expect(special.value).toBe("20");
    expect(special.getAttribute("aria-invalid")).toBe("true");
  });

  it("hides Charge without billing:create", async () => {
    renderPage(["billing:read"]);
    expect(await screen.findByLabelText("Scan or search")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Charge" })).toBeNull();
  });

  it("shows the winning offer and the posted invoice", async () => {
    renderPage(["billing:read", "billing:create"]);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B1" },
    });
    expect(screen.getByText(/Ten percent/)).toBeTruthy();
    expect(screen.getAllByText("₹2.89").length).toBeGreaterThan(0);
    expect(screen.getAllByText("₹1.45").length).toBeGreaterThan(0);
    expect(screen.getAllByText("₹1.44").length).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "flat" } });
    fireEvent.change(screen.getByLabelText("Rupees"), { target: { value: "2" } });
    expect(screen.getAllByText("₹25.00").length).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.click(screen.getByRole("radio", { name: "Card" }));
    expect(screen.queryByLabelText("Reference number")).toBeNull();
    fireEvent.click(screen.getByRole("radio", { name: "Cash" }));
    fireEvent.click(screen.getByRole("radio", { name: "UPI" }));
    expect(screen.queryByLabelText("Reference number")).toBeNull();
    fireEvent.click(screen.getByRole("radio", { name: "Card" }));
    fireEvent.change(screen.getByLabelText("Loose for Crocin Advance"), {
      target: { value: "2" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
    expect(postedBills.some((body) => body.includes("tenderReference"))).toBe(false);
    expect(postedBills.some((body) => body.includes('"looseQty":2'))).toBe(true);
    const paper = document.querySelector(".print-area");
    expect(paper?.textContent).toContain("INV-0001");
    expect(screen.getByRole("button", { name: "New bill" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog", { name: "Invoice" })).toBeNull();
  });

  it("posts a credit bill and labels the invoice on khata", async () => {
    renderPage(["billing:read", "billing:create"]);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B1" },
    });
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.click(screen.getByRole("radio", { name: "Udhaar" }));
    expect((screen.getByRole("radio", { name: "Udhaar" }) as HTMLInputElement).checked).toBe(true);
    expect(await screen.findByText(/Credit limit ₹0.00/)).toBeTruthy();
    expect(screen.queryByText("Udhaar is above the credit limit")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice INV-0001 · on khata" })).toBeTruthy();
    expect(postedBills.some((body) => body.includes('"tender":"udhaar"'))).toBe(true);
  });

  it("fills a known customer from the phone and posts udhaar within the limit", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/pharmacy/bills") && method === "POST") {
          return json({ bill: { ...posted.bill, tender: "udhaar" } }, 201);
        }
        if (url.includes("/pharmacy/bills/customer")) {
          if (url.includes("9000000000")) {
            return json({
              customer: {
                known: false,
                phone: "9000000000",
                name: null,
                creditLimit: "0.00",
                outstanding: "0.00",
              },
            });
          }
          if (url.includes("9111111111")) return json({ detail: "down" }, 500);
          return json({
            customer: {
              known: true,
              phone: "9886012345",
              name: "Ada",
              creditLimit: "500.00",
              outstanding: "0.00",
            },
          });
        }
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/offers")) return json(offers);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B1" },
    });
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Walk-in Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    expect(await screen.findByText(/Known customer/)).toBeTruthy();
    expect((screen.getByLabelText("Customer name") as HTMLInputElement).value).toBe("Walk-in Ada");
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9000000000" } });
    expect(await screen.findByText(/New customer/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    expect(await screen.findByDisplayValue("Ada")).toBeTruthy();
    expect(screen.getByText(/Credit limit ₹500.00/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9000000000" } });
    await waitFor(() =>
      expect((screen.getByLabelText("Customer name") as HTMLInputElement).value).toBe(""),
    );
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9111111111" } });
    await waitFor(() => expect(screen.queryByText(/Credit limit/)).toBeNull());
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    expect(await screen.findByText(/Known customer/)).toBeTruthy();
    fireEvent.click(screen.getByRole("radio", { name: "Udhaar" }));
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice INV-0001 · on khata" })).toBeTruthy();
    expect(document.querySelector(".print-area")?.textContent).toContain("Udhaar");
    const print = vi.spyOn(window, "print").mockImplementation(() => undefined);
    fireEvent.keyDown(window, { key: "Enter", ctrlKey: true });
    expect(screen.getByRole("dialog", { name: "Invoice INV-0001 · on khata" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Print" }));
    print.mockRestore();
  });

  it("ignores a customer lookup that finishes after the phone changes", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    let release: ((value: Response) => void) | undefined;
    let fail: ((reason?: unknown) => void) | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/bills/customer") && url.includes("9886012345")) {
          return new Promise<Response>((resolve) => {
            release = resolve;
          });
        }
        if (url.includes("/pharmacy/bills/customer") && url.includes("9000000000")) {
          return new Promise<Response>((_resolve, reject) => {
            fail = reject;
          });
        }
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/offers")) return json(offers);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    const view = render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.change(await screen.findByLabelText("Phone"), { target: { value: "9886012345" } });
    await waitFor(() => expect(release).toBeTypeOf("function"));
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9000000000" } });
    release?.(
      json({
        customer: {
          known: true,
          phone: "9886012345",
          name: "Ada",
          creditLimit: "500.00",
          outstanding: "0.00",
        },
      }),
    );
    await waitFor(() => expect(fail).toBeTypeOf("function"));
    view.unmount();
    fail?.(new Error("down"));
    await act(async () => {
      await Promise.resolve();
    });
  });

  it("hides charge when nobody is signed in", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({})),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByLabelText("Scan or search")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Charge" })).toBeNull();
    expect(canOpenBilling("owner", [])).toBe(true);
  });

  it("walks the counter keys and refuses stock that cannot be billed", async () => {
    const stock = {
      products: [
        inventory.products[0],
        {
          ...inventory.products[0],
          productId: "med-b",
          name: "Dolo",
          prescriptionRequired: false,
        },
        {
          ...inventory.products[0],
          productId: "unk",
          name: "Unknown",
          prescriptionRequired: null,
        },
        {
          ...inventory.products[0],
          productId: "out",
          name: "Gone",
          prescriptionRequired: false,
          batches: [],
        },
        {
          ...inventory.products[0],
          productId: "gst",
          name: "No Gst",
          prescriptionRequired: false,
          batches: [{ batchNo: "GX", expiry: "2027-06", qty: 2, rate: "1.00", mrp: "2.00" }],
        },
      ],
    };
    renderPage(["billing:read", "billing:create"], { ...inventory, ...stock } as typeof inventory);
    const scan = (await screen.findByLabelText("Scan or search")) as HTMLInputElement;
    fireEvent.keyDown(scan, { key: "ArrowDown" });
    fireEvent.keyDown(scan, { key: "ArrowUp" });
    scan.blur();
    fireEvent.keyDown(window, { key: "/" });
    expect(document.activeElement).toBe(scan);
    const area = document.createElement("textarea");
    document.body.append(area);
    area.focus();
    fireEvent.keyDown(window, { key: "/" });
    expect(document.activeElement).toBe(area);
    area.remove();
    screen.getByLabelText("Extra discount").focus();
    fireEvent.keyDown(window, { key: "F2" });
    fireEvent.keyDown(window, { key: "F4" });
    expect(document.activeElement?.id).toBe("patient-phone");
    fireEvent.keyDown(window, { key: "F3" });
    fireEvent.keyDown(window, { key: "Escape" });
    fireEvent.keyDown(window, { key: "Enter", metaKey: true });

    fireEvent.change(scan, { target: { value: "nope" } });
    expect(await screen.findByText(/No medicine matches/)).toBeTruthy();
    fireEvent.mouseDown(screen.getByRole("button", { name: "Clear" }));
    expect(scan.value).toBe("");

    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByRole("option", { name: /Crocin Advance/ })).toBeTruthy();
    fireEvent.keyDown(scan, { key: "ArrowDown" });
    fireEvent.keyDown(scan, { key: "Enter", ctrlKey: true });
    expect(scan.value).toBe("med-a");
    fireEvent.mouseDown(screen.getByRole("option", { name: /Crocin Advance/ }));
    fireEvent.change(scan, { target: { value: "med-b" } });
    expect(await screen.findByRole("option", { name: /Dolo/ })).toBeTruthy();
    fireEvent.keyDown(scan, { key: "ArrowDown" });
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(screen.getByLabelText("Quantity for Dolo")).toBeTruthy();

    const qty = screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement;
    fireEvent.change(qty, { target: { value: "2a" } });
    fireEvent.change(qty, { target: { value: "" } });
    fireEvent.blur(qty);
    fireEvent.blur(qty);
    fireEvent.keyDown(qty, { key: "+" });
    fireEvent.keyDown(qty, { key: "=" });
    fireEvent.keyDown(qty, { key: "-" });
    fireEvent.keyDown(qty, { key: "_" });
    fireEvent.keyDown(qty, { key: "ArrowDown" });
    fireEvent.keyDown(screen.getByLabelText("Quantity for Dolo"), { key: "ArrowUp" });
    fireEvent.keyDown(qty, { key: "ArrowUp" });
    fireEvent.keyDown(qty, { key: "Enter", shiftKey: true });
    expect(document.activeElement).toBe(scan);
    const special = screen.getByLabelText(
      "Special discount for Crocin Advance",
    ) as HTMLSelectElement;
    fireEvent.change(special, { target: { value: "percent" } });
    special.tabIndex = -1;
    qty.focus();
    fireEvent.keyDown(qty, { key: "Enter" });
    fireEvent.keyDown(qty, { key: "Enter", ctrlKey: true });
    for (const [id, label, notice] of [
      ["unk", "Unknown", "Prescription status is unknown"],
      ["out", "Gone", "Out of stock"],
      ["gst", "No Gst", "GST rate is unknown"],
    ] as const) {
      fireEvent.change(scan, { target: { value: id } });
      expect(await screen.findByRole("option", { name: new RegExp(label) })).toBeTruthy();
      fireEvent.keyDown(scan, { key: "Enter" });
      expect(screen.getByText(notice)).toBeTruthy();
    }

    document.querySelectorAll("input, select, button").forEach((node) => {
      if (node !== qty) (node as HTMLInputElement).disabled = true;
    });
    fireEvent.keyDown(qty, { key: "Enter" });
    qty.focus();
    fireEvent.keyDown(window, { key: "Backspace", altKey: true });
    fireEvent.keyDown(window, { key: "F2" });
    document.body.focus();
    fireEvent.keyDown(window, { key: "Backspace", altKey: true });
  });

  it("stops a discount that only breaks once the batch or quantity changes", async () => {
    const stock = {
      products: [
        {
          ...inventory.products[0],
          batches: [
            { batchNo: "HI", expiry: "2027-06", qty: 8, rate: "10.00", mrp: "30.00", gst: 12 },
            { batchNo: "LO", expiry: "2027-08", qty: 8, rate: "1.00", mrp: "4.00", gst: 12 },
          ],
        },
      ],
    };
    renderPage(["billing:read", "billing:create"], { ...inventory, ...stock } as typeof inventory);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    const qty = screen.getByLabelText("Quantity for Crocin Advance");
    fireEvent.change(qty, { target: { value: "4" } });
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "flat" },
    });
    fireEvent.change(screen.getByLabelText("Special value for Crocin Advance"), {
      target: { value: "2" },
    });
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "LO" },
    });
    expect(await screen.findByText(/Staff can give up to ₹/)).toBeTruthy();
    expect(
      screen.getByLabelText("Special value for Crocin Advance").getAttribute("aria-invalid"),
    ).toBe("true");
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.change(screen.getByLabelText("Amount Received"), { target: { value: "..." } });
    fireEvent.change(screen.getByLabelText("Amount Received"), { target: { value: "1000" } });
    fireEvent.keyDown(window, { key: "Enter", ctrlKey: true });
    expect(screen.queryByRole("dialog", { name: "Invoice" })).toBeNull();
  });

  it("bills a prescription and shows the saved failure", async () => {
    const rx = {
      products: [{ ...inventory.products[0], prescriptionRequired: true }],
    };
    writeSession({
      ...session,
      account: {
        ...session.account,
        permissions: ["billing:read", "billing:create"],
        pharmacyRole: "staff",
      },
    });
    const pending: { release: ((value: Response) => void) | null } = { release: null };
    const posts: Array<string | null> = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/pharmacy/bills") && method === "POST") {
          posts.push(new Headers(init?.headers).get("Idempotency-Key"));
          return new Promise<Response>((resolve) => {
            pending.release = resolve;
          });
        }
        if (url.includes("/pharmacy/inventory")) return json(rx);
        if (url.includes("/pharmacy/offers")) return json({ products: [] });
        if (url.includes("/pharmacy/invoice-settings")) return json({ detail: "down" }, 500);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    expect(await screen.findByLabelText("Prescribed by *")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    expect(screen.getByRole("link", { name: "Find this phone in sales" })).toBeTruthy();
    expect(screen.getByText("Enter the doctor for the prescription medicine.")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    fireEvent.keyDown(window, { key: "Enter", ctrlKey: true });
    expect(posts).toHaveLength(0);
    fireEvent.change(screen.getByLabelText("Prescribed by *"), { target: { value: "Rao" } });
    fireEvent.change(screen.getByLabelText("Prescription number"), { target: { value: "RX-1" } });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    await waitFor(() => expect(posts).toHaveLength(1));
    fireEvent.keyDown(window, { key: "Enter", ctrlKey: true });
    await act(async () => undefined);
    expect(posts).toHaveLength(1);
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    pending.release?.(json({ detail: "Counter is closed" }, 500));
    expect(await screen.findByRole("alert")).toHaveProperty("textContent", "Counter is closed");
    expect(screen.getAllByText("Counter is closed").length).toBeGreaterThan(1);
    fireEvent.keyDown(window, { key: "Enter", ctrlKey: true });
    await waitFor(() => expect(posts).toHaveLength(2));
    expect(posts[1]).toBe(posts[0]);
  });

  it("restores matching ids and reports a line the shelf no longer has", async () => {
    const store = createAppStore();
    store.dispatch(
      linesReplaced([
        {
          key: "a",
          productId: "med-a",
          batchNo: "B1",
          qty: 1,
          discountType: "none",
          discountValue: 0,
        },
        {
          key: "b",
          productId: "MED-A",
          batchNo: null,
          qty: 1,
          discountType: "flat",
          discountValue: 1,
        },
        {
          key: "c",
          productId: "gone",
          batchNo: "Z",
          qty: 1,
          discountType: "none",
          discountValue: 0,
        },
        {
          key: "d",
          productId: "bad",
          batchNo: "B",
          qty: 1,
          discountType: "none",
          discountValue: 0,
        },
      ]),
    );
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("q=bad")) return json({ detail: "no" }, 500);
        if (url.includes("q=gone"))
          return json({ products: [{ ...inventory.products[0], productId: "other" }] });
        if (url.includes("/pharmacy/inventory")) {
          return json({
            products: [{ ...inventory.products[0], productId: "other" }, inventory.products[0]],
          });
        }
        if (url.includes("/pharmacy/offers")) return json(offers);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={store}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText(/saved item could not be restored/i)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Special discount for MED-A"), {
      target: { value: "percent" },
    });
    fireEvent.change(screen.getAllByLabelText("Batch for Crocin Advance")[0]!, {
      target: { value: "" },
    });
    fireEvent.change(screen.getByLabelText("Batch for gone"), { target: { value: "" } });
  });

  it("skips the merge when none of the saved products come back", async () => {
    const store = createAppStore();
    store.dispatch(
      linesReplaced([
        {
          key: "c",
          productId: "gone",
          batchNo: "Z",
          qty: 1,
          discountType: "none",
          discountValue: 0,
        },
      ]),
    );
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/inventory")) return json({ products: [] });
        if (url.includes("/pharmacy/offers")) return json({ offers: [], products: [] });
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={store}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText(/saved item could not be restored/i)).toBeTruthy();
  });

  it("moves between rows and refuses a bill discount that the quantity outgrows", async () => {
    const priced = {
      ...inventory.products[0],
      batches: [{ ...inventory.products[0].batches[0], qty: 8, mrp: "200.00" }],
    };
    const dolo = { ...priced, productId: "med-b", name: "Dolo" };
    renderPage(["billing:read", "billing:create"], { ...inventory, products: [priced, dolo] });
    const scan = (await screen.findByLabelText("Scan or search")) as HTMLInputElement;
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByRole("option", { name: /Crocin Advance/ })).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(await screen.findByLabelText("Quantity for Crocin Advance")).toBeTruthy();
    fireEvent.change(scan, { target: { value: "med-b" } });
    expect(await screen.findByRole("option", { name: /Dolo/ })).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(await screen.findByLabelText("Quantity for Dolo")).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Escape" });
    await waitFor(() => expect(screen.queryByRole("listbox", { name: "Matches" })).toBeNull());
    fireEvent.keyDown(scan, { key: "ArrowDown" });
    const first = screen.getByLabelText("Quantity for Crocin Advance");
    const second = screen.getByLabelText("Quantity for Dolo");
    await waitFor(() => expect(document.activeElement).toBe(first));
    fireEvent.keyDown(first, { key: "ArrowDown" });
    await waitFor(() => expect(document.activeElement).toBe(second));
    fireEvent.keyDown(second, { key: "ArrowDown" });
    await waitFor(() => expect(document.activeElement?.id).toBe("patient-phone"));
    fireEvent.change(first, { target: { value: "2" } });
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "flat" },
    });
    fireEvent.change(screen.getByLabelText("Special value for Crocin Advance"), {
      target: { value: "12" },
    });
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "percent" },
    });
    expect(screen.getByText("Staff can give up to 10% off. Enter 10 or less.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "none" },
    });
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "flat" } });
    fireEvent.change(screen.getByLabelText("Rupees"), { target: { value: "30" } });
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "percent" } });
    expect(
      screen.getAllByText("Staff can give up to 10% off. Enter 10 or less.").length,
    ).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "flat" } });
    fireEvent.change(screen.getByLabelText("Rupees"), { target: { value: "30" } });
    expect(screen.queryByText("Staff can give up to 10% off. Enter 10 or less.")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Remove Dolo" }));
    fireEvent.change(first, { target: { value: "1" } });
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.keyDown(window, { key: "Enter", ctrlKey: true });
    expect(screen.getAllByText(/Staff can give up to ₹/).length).toBeGreaterThan(0);
    expect(screen.queryByRole("dialog", { name: "Invoice" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Remove Crocin Advance" }));
    expect(document.activeElement).toBe(scan);
  });

  it("drops a search that ends after the query or the saved row is gone", async () => {
    const pending: {
      url: string;
      resolve: (value: Response) => void;
      reject: (reason?: unknown) => void;
    }[] = [];
    const store = createAppStore();
    store.dispatch(
      linesReplaced([
        {
          key: "h",
          productId: "hold",
          batchNo: "B1",
          qty: 1,
          discountType: "none",
          discountValue: 0,
        },
      ]),
    );
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn((input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/offers"))
          return Promise.resolve(json({ offers: [], products: [] }));
        if (url.includes("/pharmacy/invoice-settings")) return Promise.resolve(json(settings));
        if (url.includes("/pharmacy/inventory")) {
          return new Promise<Response>((resolve, reject) => {
            pending.push({ url, resolve, reject });
          });
        }
        return Promise.resolve(json({ detail: "no" }, 404));
      }),
    );
    render(
      <Provider store={store}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    await waitFor(() => expect(pending.some((item) => item.url.includes("q=hold"))).toBe(true));
    fireEvent.click(screen.getByRole("button", { name: "Remove hold" }));
    pending.find((item) => item.url.includes("q=hold"))?.resolve(json({ products: [] }));
    const scan = screen.getByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "ab" } });
    await waitFor(() => expect(pending.some((item) => item.url.includes("q=ab"))).toBe(true));
    fireEvent.change(scan, { target: { value: "" } });
    await new Promise((resolve) => setTimeout(resolve, 400));
    pending
      .filter((item) => item.url.includes("q=ab"))
      .at(-1)
      ?.resolve(json({ products: [], total: 0 }));
    fireEvent.change(scan, { target: { value: "zz" } });
    await waitFor(() => expect(pending.some((item) => item.url.includes("q=zz"))).toBe(true));
    pending
      .filter((item) => item.url.includes("q=zz"))
      .at(-1)
      ?.reject(new Error("down"));
    fireEvent.change(scan, { target: { value: "yy" } });
    await waitFor(() => expect(pending.some((item) => item.url.includes("q=yy"))).toBe(true));
    fireEvent.change(scan, { target: { value: "" } });
    await new Promise((resolve) => setTimeout(resolve, 400));
    pending
      .filter((item) => item.url.includes("q=yy"))
      .at(-1)
      ?.reject(new Error("down"));
    fireEvent.change(scan, { target: { value: "qq" } });
    await waitFor(() => expect(pending.some((item) => item.url.includes("q=qq"))).toBe(true));
    cleanup();
    pending
      .filter((item) => item.url.includes("q=qq"))
      .at(-1)
      ?.reject(new Error("down"));
    await act(async () => {
      await Promise.resolve();
    });
  });

  it("shows IGST for a hospital in another state, before and after the bill", async () => {
    writeSession(session);
    const hospital = {
      name: "City Hospital",
      phone: "9886012345",
      contactName: "Neel",
      outstanding: "0.00",
      advance: "0.00",
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (init?.method === "POST") {
          return json(
            {
              bill: {
                ...posted.bill,
                tender: "udhaar",
                buyerGstin: "27ABCDE1234F1Z5",
                interstate: true,
              },
            },
            201,
          );
        }
        if (url.includes("/pharmacy/hospitals")) {
          return json({
            hospitals: [
              { ...hospital, id: "h1", gstin: "27ABCDE1234F1Z5" },
              { ...hospital, id: "h2", name: "Same State", gstin: "29ZZZZZ1234F1Z5" },
              { ...hospital, id: "h3", name: "No Number", gstin: null },
            ],
          });
        }
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/hospital-billing?hospital=h1"]}>
          <BillingPage mode="hospital" />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("columnheader", { name: "IGST" })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "CGST" })).toBeNull();
    for (const id of ["h2", "h3"]) {
      fireEvent.change(screen.getByLabelText("Hospital"), { target: { value: id } });
      expect(screen.queryByText("IGST")).toBeNull();
      expect(screen.getByRole("columnheader", { name: "CGST" })).toBeTruthy();
    }
    fireEvent.change(screen.getByLabelText("Hospital"), { target: { value: "h1" } });
    const scan = screen.getByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B1" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    const invoice = within(await screen.findByRole("dialog"));
    expect(invoice.getByText("27ABCDE1234F1Z5")).toBeTruthy();
    expect(invoice.getAllByText(/^IGST/).length).toBeGreaterThan(0);
    expect(invoice.queryByText(/CGST/)).toBeNull();
  });

  it("charges a hospital at the purchase rate", async () => {
    writeSession(session);
    const posts: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (method === "POST") {
          const raw = typeof init?.body === "string" ? init.body : "";
          posts.push(`${url} ${raw}`);
          return json({ bill: { ...posted.bill, tender: "udhaar" } }, 201);
        }
        if (url.includes("/pharmacy/hospitals")) {
          return json({
            hospitals: [
              {
                id: "h1",
                name: "City Hospital",
                phone: "9886012345",
                contactName: "Neel",
                outstanding: "0.00",
                advance: "0.00",
              },
            ],
          });
        }
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/hospital-billing?hospital=h1"]}>
          <BillingPage mode="hospital" />
        </MemoryRouter>
      </Provider>,
    );
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B1" },
    });
    expect(screen.getAllByText("Choose a hospital").length).toBeGreaterThan(0);
    expect((screen.getByLabelText("Hospital") as HTMLSelectElement).value).toBe("h1");
    expect(screen.queryByText("Ten percent")).toBeNull();
    expect((screen.getByLabelText("Rate for Crocin Advance") as HTMLSelectElement).value).toBe(
      "purchase",
    );
    expect(screen.queryByLabelText("Special discount for Crocin Advance")).toBeNull();
    expect(screen.queryByLabelText("Extra discount")).toBeNull();
    fireEvent.change(screen.getByLabelText("Rate for Crocin Advance"), {
      target: { value: "mrp" },
    });
    expect(screen.getByLabelText("Special discount for Crocin Advance")).toBeTruthy();
    expect(screen.getByLabelText("Extra discount")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Rate for Crocin Advance"), {
      target: { value: "purchase" },
    });
    expect(screen.queryByLabelText("Special discount for Crocin Advance")).toBeNull();
    fireEvent.keyDown(window, { key: "F2" });
    fireEvent.change(scan, { target: { value: "med-a" } });
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(await screen.findByRole("option", { name: /City Hospital/ })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Hospital"), { target: { value: "h1" } });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice INV-0001 · on khata" })).toBeTruthy();
    expect(posts.some((body) => body.includes('"tender":"udhaar"'))).toBe(true);
    expect(posts.some((body) => body.includes('"rate":"purchase"'))).toBe(true);
    expect(posts.some((body) => body.includes("City Hospital"))).toBe(true);
  });

  it("charges a hospital line at MRP with a discount", async () => {
    writeSession(session);
    const posts: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (method === "POST") {
          const raw = typeof init?.body === "string" ? init.body : "";
          posts.push(`${url} ${raw}`);
          return json({ bill: { ...posted.bill, tender: "udhaar" } }, 201);
        }
        if (url.includes("/pharmacy/hospitals")) {
          return json({
            hospitals: [
              {
                id: "h1",
                name: "City Hospital",
                phone: "9886012345",
                contactName: "Neel",
                outstanding: "0.00",
                advance: "0.00",
              },
            ],
          });
        }
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/hospital-billing?hospital=h1"]}>
          <BillingPage mode="hospital" />
        </MemoryRouter>
      </Provider>,
    );
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Rate for Crocin Advance"), {
      target: { value: "mrp" },
    });
    fireEvent.keyDown(window, { key: "F2" });
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "percent" },
    });
    fireEvent.change(screen.getByLabelText("Special value for Crocin Advance"), {
      target: { value: "10" },
    });
    fireEvent.change(screen.getByLabelText("Hospital"), { target: { value: "h1" } });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice INV-0001 · on khata" })).toBeTruthy();
    expect(posts.some((body) => body.includes('"rate":"mrp"'))).toBe(true);
  });

  it("bills a walk-in without a name and sends a partial cash remainder as paid", async () => {
    renderPage(["billing:read", "billing:create"]);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.click(screen.getByRole("radio", { name: "Udhaar" }));
    fireEvent.click(screen.getByRole("radio", { name: "Walk In" }));
    expect((screen.getByRole("radio", { name: "Cash" }) as HTMLInputElement).checked).toBe(true);
    fireEvent.click(screen.getByRole("radio", { name: "Details" }));
    fireEvent.click(screen.getByRole("radio", { name: "Walk In" }));
    expect(screen.queryByLabelText("Phone")).toBeNull();
    expect((screen.getByRole("radio", { name: "Udhaar" }) as HTMLInputElement).disabled).toBe(true);
    fireEvent.change(screen.getByLabelText("Amount Received"), { target: { value: "10" } });
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    expect(screen.getAllByText("Walk-in bills must be paid in full.").length).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Amount Received"), { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
    expect(postedBills.some((body) => body.includes('"patientName":"Walk - In"'))).toBe(true);
    expect(postedBills.some((body) => body.includes('"patientPhone":"9999999999"'))).toBe(true);
  });

  it("posts a partial cash amount so the balance can go to udhaar", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["billing:read", "billing:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/pharmacy/bills") && method === "POST") {
          const raw =
            input instanceof Request
              ? await input.clone().text()
              : typeof init?.body === "string"
                ? init.body
                : "";
          postedBills.push(raw);
          return json({ bill: { ...posted.bill, tender: "cash" } }, 201);
        }
        if (url.includes("/pharmacy/bills/customer")) {
          return json({
            customer: {
              known: true,
              phone: "9886012345",
              name: "Ada",
              creditLimit: "500.00",
              outstanding: "0.00",
            },
          });
        }
        if (url.includes("/pharmacy/inventory")) return json(inventory);
        if (url.includes("/pharmacy/offers")) return json(offers);
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <BillingPage />
        </MemoryRouter>
      </Provider>,
    );
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    typeQty("Crocin Advance");
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    expect(await screen.findByText(/Credit limit ₹500.00/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Amount Received"), { target: { value: "10" } });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
    expect(postedBills.some((body) => body.includes('"paid":"10.00"'))).toBe(true);
  });

  it("accepts a loose quantity when the product pack size is missing", async () => {
    renderPage(["billing:read", "billing:create"], {
      ...inventory,
      products: [{ ...inventory.products[0]!, unitsPerPack: undefined }],
    });
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "para" } });
    expect(await screen.findByText(/Paracetamol/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    fireEvent.change(await screen.findByLabelText("Loose for Crocin Advance"), {
      target: { value: "2" },
    });
    expect((screen.getByLabelText("Loose for Crocin Advance") as HTMLInputElement).value).toBe("2");
  });

  it("clears qty and loose when the cashier empties the field", async () => {
    renderPage(["billing:read", "billing:create"]);
    const scan = await screen.findByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "med-a" } });
    expect(await screen.findByText(/Crocin Advance/)).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    const qty = screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement;
    const loose = screen.getByLabelText("Loose for Crocin Advance") as HTMLInputElement;
    fireEvent.change(qty, { target: { value: "4" } });
    expect(qty.value).toBe("4");
    fireEvent.change(qty, { target: { value: "" } });
    expect(qty.value).toBe("");
    fireEvent.blur(qty);
    expect(qty.value).toBe("");
    expect(screen.getByText(/Units 0/)).toBeTruthy();
    fireEvent.change(loose, { target: { value: "3" } });
    expect(loose.value).toBe("3");
    fireEvent.change(loose, { target: { value: "" } });
    expect(loose.value).toBe("");
    fireEvent.blur(loose);
    expect(loose.value).toBe("");
    expect(screen.getByText(/Units 0/)).toBeTruthy();
  });
});
