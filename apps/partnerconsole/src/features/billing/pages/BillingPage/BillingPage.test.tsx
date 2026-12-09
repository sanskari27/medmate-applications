import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/app/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/types";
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
      batches: [{ batchNo: "B1", expiry: "2027-06", qty: 5, rate: "10.00", mrp: "30.00", gst: 12 }],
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
    payMode: "cash",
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
        const payload =
          input instanceof Request ? ((await input.clone().json()) as { payMode?: string }) : {};
        return json({ bill: { ...posted.bill, payMode: payload.payMode ?? "cash" } }, 201);
      }
      if (url.includes("/pharmacy/inventory")) return json(stock);
      if (url.includes("/pharmacy/offers")) return json(offers);
      if (url.includes("/pharmacy/invoice-settings")) return json(settings);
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
  requested.length = 0;
});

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
    expect(screen.getByRole("columnheader", { name: "CGST" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "SGST" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Discount" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Amount" })).toBeTruthy();
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(screen.getByLabelText("Batch for Crocin Advance")).toBeTruthy();
    expect(screen.getByLabelText("Special discount for Crocin Advance")).toBeTruthy();
    const qty = screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement;
    fireEvent.change(qty, { target: { value: "4" } });
    expect(qty.value).toBe("4");
    fireEvent.keyDown(qty, { key: "F3" });
    expect(document.activeElement).toBe(scan);
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    expect(
      (screen.getByRole("radio", { name: "UPI — not available yet" }) as HTMLInputElement).disabled,
    ).toBe(true);
    expect(
      (screen.getByRole("radio", { name: "Card — not available yet" }) as HTMLInputElement)
        .disabled,
    ).toBe(true);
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
    renderPage(["billing:read", "billing:create"], dolo);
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
    fireEvent.change(screen.getByLabelText("Patient name"), { target: { value: "Ada" } });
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
    expect((screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement).value).toBe(
      "1",
    );
    expect(screen.getByText(/Units 1/)).toBeTruthy();
    expect(screen.getAllByText("₹30.00").length).toBeGreaterThan(0);
    expect(
      requested
        .slice(beforeLeave)
        .some((url) => url.includes("/pharmacy/inventory") && url.includes("q=med-a")),
    ).toBe(true);
    fireEvent.change(screen.getByLabelText("Patient name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    expect((screen.getByRole("button", { name: "Charge" }) as HTMLButtonElement).disabled).toBe(
      false,
    );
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
    expect(screen.getByText("Discount cannot exceed 10%")).toBeTruthy();
    expect(special.value).toBe("0");
    fireEvent.change(special, { target: { value: "100" } });
    expect(screen.getByText("Discount cannot exceed 10%")).toBeTruthy();
    expect(special.value).toBe("0");
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "percent" } });
    const percent = screen.getByLabelText("Percent") as HTMLInputElement;
    fireEvent.change(percent, { target: { value: "100" } });
    expect(screen.getByText("Discount cannot exceed 10%")).toBeTruthy();
    expect(percent.value).toBe("0");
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
    expect(screen.queryByText("Discount cannot exceed 10%")).toBeNull();
    fireEvent.change(special, { target: { value: "100" } });
    expect(screen.getByText("Discount is below cost")).toBeTruthy();
    expect(special.value).toBe("20");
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
    fireEvent.change(screen.getByLabelText("Patient name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice" })).toBeTruthy();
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
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B1" },
    });
    fireEvent.change(screen.getByLabelText("Patient name"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.click(screen.getByRole("radio", { name: "Credit" }));
    expect((screen.getByRole("radio", { name: "Credit" }) as HTMLInputElement).checked).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
    expect(await screen.findByRole("dialog", { name: "Invoice INV-0001 · on khata" })).toBeTruthy();
    expect(document.querySelector(".print-area")?.textContent).toContain("Credit");
  });
});
