import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { act } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { OnlineOrdersPage } from "./OnlineOrdersPage";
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

const settings = {
  template: "classic",
  accent: "#1B3D29",
  title: "TAX INVOICE",
  prefix: "INV-",
  signatory: "Asha Rao",
  bankLine: "",
  showBank: false,
  terms: "",
  showLogo: true,
  showStamp: true,
  logo: { contentType: "image/png", url: "https://example.com/logo.png" },
  signature: { contentType: "image/png", url: "https://example.com/signature.png" },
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

function order(patch: Partial<OnlineOrder> = {}): OnlineOrder {
  return {
    id: "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
    status: "CONFIRMATION_PENDING",
    statusNote: null,
    paymentMethod: "CASH",
    paymentStatus: "PENDING",
    deliveryType: "HOME_DELIVERY",
    lines: [
      {
        pharmacyId: "pharmacy-1",
        productId: "p1",
        name: "Crocin",
        image: null,
        qty: 1,
        unitPrice: "10.00",
        lineTotal: "10.00",
        requiresPrescription: false,
      },
    ],
    address: {
      label: "Home",
      line1: "12 Market",
      line2: null,
      landmark: null,
      city: "Bengaluru",
      pincode: "560001",
      receiverName: "Ada",
      receiverPhone: "9886012345",
    },
    merchandise: "10.00",
    deliveryFee: "0.00",
    discount: "0.00",
    payable: "10.00",
    createdAt: "2026-11-13T09:00:00Z",
    updatedAt: "2026-11-13T09:00:00Z",
    ...patch,
  };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(body: unknown, status = 200, path = "/online-orders") {
  const orders = Array.isArray(body) ? body : [];
  writeSession(session);
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      if (url.includes("/export")) {
        return new Response("id\n1\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      if (url.includes("/pharmacy/invoice-settings")) {
        return json({ success: true, data: settings });
      }
      if (url.includes("/decision")) {
        return json({ success: true, data: orders[0] ?? order({ status: "ASSIGNING_RIDER" }) });
      }
      if (status >= 400) return json(body, status);
      if (url.includes("/online-orders/") && !url.endsWith("/online-orders")) {
        const id = url.split("/online-orders/")[1]?.split("?")[0];
        const found = orders.find((row) => row.id === id) ?? orders[0] ?? order();
        return json({ success: true, data: found });
      }
      return json({
        success: true,
        data: {
          orders,
          stats: { orders: orders.length, active: orders.length, spentOnDelivered: "0.00" },
        },
      });
    }),
  );
  render(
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
          <Routes>
            <Route path="/online-orders" element={<OnlineOrdersPage />} />
            <Route path="/online-orders/:orderId" element={<OnlineOrdersPage />} />
          </Routes>
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("OnlineOrdersPage", () => {
  it("lists one named order and an unknown customer", async () => {
    renderPage([
      order(),
      order({
        id: "bbbbbbbb-bbbb-cccc-dddd-eeeeeeeeeeee",
        address: { receiverPhone: "9999999999", receiverName: "Bea" } as OnlineOrder["address"],
        payable: "",
      }),
      order({
        id: "cccccccc-bbbb-cccc-dddd-eeeeeeeeeeee",
        address: null,
      }),
      order({
        id: "dddddddd-bbbb-cccc-dddd-eeeeeeeeeeee",
        status: "CANCELLED",
        address: {
          label: "Home",
          line1: "12 Market",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Cara",
          receiverPhone: "9886011111",
        },
      }),
      order({
        id: "eeeeeeee-bbbb-cccc-dddd-eeeeeeeeeeee",
        status: "ON_HOLD",
        paymentMethod: "UPI",
        paymentStatus: null,
        address: {
          label: "Home",
          line1: "12 Market",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Dev",
          receiverPhone: "9886022222",
        },
      }),
    ]);
    expect(await screen.findByText("Ada")).toBeTruthy();
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:orders");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    expect(screen.getByText(/\+91 99999 99999/)).toBeTruthy();
    expect(screen.getByText("Bea")).toBeTruthy();
    expect(screen.getByText("Unknown customer")).toBeTruthy();
    expect(screen.getByText("Cancelled")).toBeTruthy();
    expect(screen.getByText("On Hold")).toBeTruthy();
    expect(screen.getAllByText("Home Delivery").length).toBeGreaterThan(0);
    expect(screen.getByText("—")).toBeTruthy();
    fireEvent.click(screen.getAllByText("Crocin")[0]!);
    expect(await screen.findByRole("dialog")).toBeTruthy();
    expect(screen.queryByText("Status history")).toBeNull();
    expect(screen.queryByRole("button", { name: "Share" })).toBeNull();
    expect(screen.queryByRole("button", { name: /Pack/ })).toBeNull();
    expect(screen.getByRole("tab", { name: "Details" }).getAttribute("aria-selected")).toBe("true");
    fireEvent.click(screen.getByRole("tab", { name: "Invoice" }));
    expect(screen.getByRole("tab", { name: "Invoice" }).getAttribute("aria-selected")).toBe("true");
    fireEvent.click(screen.getByRole("tab", { name: "Details" }));
    vi.spyOn(window, "print").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "Print / PDF" }));
    fireEvent.keyDown(window, { key: "Escape" });
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getAllByRole("button", { name: "Accept" })[0]!);
    fireEvent.click(screen.getAllByRole("button", { name: "Reject" })[0]!);
    expect(await screen.findByRole("dialog")).toBeTruthy();
    fireEvent.click(screen.getByText("Close"));
    fireEvent.click(screen.getAllByRole("button", { name: "View and print invoice" })[0]!);
    expect(await screen.findByRole("dialog")).toBeTruthy();
    fireEvent.click(screen.getByText("Close"));
    expect(screen.getByText("Dev")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "All (5)" }));
  });

  it("shows rider name and phone after a rider is assigned", async () => {
    renderPage([
      order({
        status: "RIDER_ASSIGNED",
        rider: { accountId: "rider-1", displayName: "Ravi", phone: "9800011133" },
      }),
      order({
        id: "bbbbbbbb-bbbb-cccc-dddd-eeeeeeeeeeee",
        status: "RIDER_ARRIVED_PHARMACY",
        rider: { accountId: "rider-2", displayName: "Kiran", phone: "9800011144" },
        address: {
          label: "Home",
          line1: "12 Market",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Bea",
          receiverPhone: "9999999999",
        },
      }),
      order({
        id: "cccccccc-bbbb-cccc-dddd-eeeeeeeeeeee",
        status: "ASSIGNING_RIDER",
        address: {
          label: "Home",
          line1: "12 Market",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Cara",
          receiverPhone: "9886011111",
        },
      }),
      order({
        id: "dddddddd-bbbb-cccc-dddd-eeeeeeeeeeee",
        status: "RIDER_ASSIGNED",
        rider: { accountId: "rider-3", displayName: "  ", phone: null },
        address: {
          label: "Home",
          line1: "12 Market",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Dev",
          receiverPhone: "9886022222",
        },
      }),
    ]);
    expect(await screen.findByText("Ravi · +91 98000 11133")).toBeTruthy();
    expect(screen.getByText("Kiran · +91 98000 11144")).toBeTruthy();
    expect(screen.getByText("Rider")).toBeTruthy();
    fireEvent.click(screen.getByText("Ada"));
    const assigned = await screen.findByRole("dialog");
    expect(within(assigned).getByText("Rider")).toBeTruthy();
    expect(within(assigned).getByText("Ravi")).toBeTruthy();
    expect(within(assigned).getByText("Rider phone")).toBeTruthy();
    expect(within(assigned).getByText("+91 98000 11133")).toBeTruthy();
    fireEvent.keyDown(window, { key: "Escape" });
    fireEvent.click(screen.getByText("Dev"));
    const unnamed = await screen.findByRole("dialog");
    expect(within(unnamed).getByText("Rider")).toBeTruthy();
    expect(within(unnamed).getAllByText("—").length).toBeGreaterThan(1);
    fireEvent.keyDown(window, { key: "Escape" });
    fireEvent.click(screen.getByText("Cara"));
    const waiting = await screen.findByRole("dialog");
    expect(within(waiting).queryByText("Rider")).toBeNull();
    expect(within(waiting).queryByText("Rider phone")).toBeNull();
  });

  it("filters needs action and unpaid rows", async () => {
    renderPage([
      order(),
      order({
        id: "bbbbbbbb-bbbb-cccc-dddd-eeeeeeeeeeee",
        status: "ASSIGNING_RIDER",
        paymentMethod: "UPI",
        paymentStatus: "PAID",
        address: {
          label: "Home",
          line1: "12 Market",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Bea",
          receiverPhone: "9999999999",
        },
      }),
    ]);
    expect(await screen.findByText("Ada")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Needs action (1)" }));
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.queryByText("Bea")).toBeNull();
    fireEvent.click(screen.getByText("Accept or reject"));
    fireEvent.click(screen.getByText("Still to collect"));
    fireEvent.click(screen.getByRole("button", { name: "Unpaid (1)" }));
    expect(screen.getByText("Ada")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search invoice, customer, phone"), {
      target: { value: "nobody" },
    });
    expect(screen.getByText("No orders match your search.")).toBeTruthy();
  });

  it("shows the empty queue and a load error", async () => {
    renderPage([order()]);
    expect(await screen.findByText("Ada")).toBeTruthy();
    cleanup();
    renderPage([]);
    expect(await screen.findByText("No online orders waiting")).toBeTruthy();
    cleanup();
    renderPage({ detail: "Down" }, 500);
    expect(await screen.findByText("Down")).toBeTruthy();
  });

  it("shows invoice fallback and a detail load error", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/invoice-settings")) return json({ detail: "no settings" }, 500);
        if (url.includes("/online-orders/") && !url.endsWith("/online-orders")) {
          return json({ detail: "Missing detail" }, 500);
        }
        return json({
          success: true,
          data: {
            orders: [
              order({
                paymentMethod: "COD",
                prescriptionUploadId: "rx-1",
                lines: [
                  {
                    pharmacyId: "pharmacy-1",
                    productId: "p1",
                    name: "Crocin",
                    image: null,
                    qty: 1,
                    unitPrice: "",
                    lineTotal: "10.00",
                    requiresPrescription: true,
                  },
                ],
              }),
            ],
            stats: { orders: 1, active: 1, spentOnDelivered: "0.00" },
          },
        });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/online-orders"]}>
          <OnlineOrdersPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Ada")).toBeTruthy();
    fireEvent.click(screen.getByText("Crocin"));
    expect(await screen.findByRole("dialog")).toBeTruthy();
    expect(screen.getByText("Prescription attached")).toBeTruthy();
    fireEvent.click(screen.getByRole("tab", { name: "Invoice" }));
    expect(screen.getByText("Invoice settings are not loaded yet.")).toBeTruthy();
  });

  it("shows every prescription page with the signed-in request", async () => {
    const urls: string[] = [];
    writeSession(session);
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:page");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    const rx = order({
      prescriptionUploadId: "rx-1",
      prescriptionPages: 3,
      merchandise: "100.00",
      discount: "10.00",
      payable: "131.00",
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url.includes("/prescription/")) {
          urls.push(`${url} ${new Headers(init?.headers).get("Authorization")}`);
          if (url.endsWith("/2")) return json({ detail: "Gone" }, 404);
          const type = url.endsWith("/0") ? "image/png" : "application/pdf";
          return new Response(new Blob(["page"], { type }), {
            status: 200,
            headers: { "content-type": type },
          });
        }
        if (url.includes("/pharmacy/invoice-settings")) return json(settings);
        if (url.endsWith(rx.id)) return json(rx);
        return json({ orders: [rx] });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/online-orders"]}>
          <OnlineOrdersPage />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByText("Ada"));
    expect(screen.getAllByText("Opening file").length).toBe(3);
    const image = await screen.findByRole("img", { name: "Prescription page 1" });
    expect(image.getAttribute("src")).toBe("blob:page");
    expect((await screen.findByTitle("Prescription page 2")).tagName).toBe("IFRAME");
    expect(await screen.findByText("Could not open this file")).toBeTruthy();
    expect(urls[0]).toContain(
      `/api/v1/pharmacy/online-orders/${rx.id}/prescription/0 Bearer access`,
    );
    expect(urls).toHaveLength(3);
    fireEvent.click(screen.getByRole("tab", { name: "Invoice" }));
    const dialog = within(screen.getByRole("dialog"));
    expect((await dialog.findAllByText("₹90.00")).length).toBeGreaterThan(0);
    expect(dialog.queryByText("₹131.00")).toBe(null);
  });

  it("pages through past orders", async () => {
    const past = Array.from({ length: 50 }, (_, index) =>
      order({ id: `${String(index).padStart(8, "0")}-bbbb`, status: "DELIVERED" }),
    );
    let fails = false;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/history")) {
          if (fails) return json({ detail: "History down" }, 500);
          return json({ orders: url.includes("page=2") ? [past[0]] : past });
        }
        if (url.includes(past[0]!.id)) return json(past[0]);
        return json({ orders: [] });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/online-orders"]}>
          <OnlineOrdersPage />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Past orders" }));
    expect(screen.getByText("Loading past orders")).toBeTruthy();
    expect((await screen.findAllByText("Delivered")).length).toBe(50);
    expect(screen.getByRole("button", { name: "Previous" })).toHaveProperty("disabled", true);
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(await screen.findByText("Page 2")).toBeTruthy();
    await waitFor(() => expect(screen.getAllByText("Delivered")).toHaveLength(1));
    expect(screen.getByRole("button", { name: "Next" })).toHaveProperty("disabled", true);
    fireEvent.click(screen.getByText("Ada"));
    expect(await screen.findByRole("dialog")).toBeTruthy();
    fireEvent.keyDown(window, { key: "Escape" });
    fails = true;
    fireEvent.click(screen.getByRole("button", { name: "Previous" }));
    expect(await screen.findByText("History down")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Waiting orders" }));
    expect(await screen.findByText("No online orders waiting")).toBeTruthy();
  });

  it("stops and starts new online orders", async () => {
    const bodies: string[] = [];
    let fails = true;
    let open = true;
    let reads = 200;
    const stub = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.includes("/availability")) {
        if (!init?.body) return json(reads === 200 ? { open } : { detail: "Not known" }, reads);
        bodies.push(String(init?.body));
        if (fails) return json({ detail: "Try later" }, 503);
        return json(JSON.parse(String(init?.body)));
      }
      return json({ orders: [] });
    });
    vi.stubGlobal("fetch", stub);
    writeSession(session);
    const page = () =>
      render(
        <Provider store={createAppStore()}>
          <MemoryRouter initialEntries={["/online-orders"]}>
            <PageChromeProvider>
              <Header
                title="Orders"
                sub=""
                rail
                onMenu={() => undefined}
                onToggleRail={() => undefined}
              />
              <OnlineOrdersPage />
            </PageChromeProvider>
          </MemoryRouter>
        </Provider>,
      );
    page();
    fireEvent.click(await screen.findByRole("button", { name: "Stop online orders" }));
    expect(screen.queryByRole("button", { name: "Start online orders" })).toBeNull();
    expect(await screen.findByText("Try later")).toBeTruthy();
    fails = false;
    fireEvent.click(screen.getByRole("button", { name: "Stop online orders" }));
    expect(
      await screen.findByText("Online orders are stopped. Customers cannot place new orders here."),
    ).toBeTruthy();
    expect(screen.queryByText("Try later")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Start online orders" }));
    expect(await screen.findByRole("button", { name: "Stop online orders" })).toBeTruthy();
    expect(bodies).toEqual(['{"open":false}', '{"open":false}', '{"open":true}']);

    cleanup();
    open = false;
    writeSession({
      ...session,
      account: {
        ...session.account,
        pharmacyRole: "staff",
        permissions: ["online-orders:read", "online-orders:decide"],
      },
    });
    page();
    expect(await screen.findByRole("button", { name: "Start online orders" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Stop online orders" })).toBeNull();

    cleanup();
    vi.useFakeTimers();
    reads = 503;
    page();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(0);
    });
    expect(screen.getByText("Not known")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /online orders$/ })).toBeNull();
    reads = 200;
    await act(async () => {
      await vi.advanceTimersByTimeAsync(10_000);
    });
    expect(screen.queryByText("Not known")).toBeNull();
    expect(screen.getByRole("button", { name: "Start online orders" })).toBeTruthy();
    reads = 503;
    await act(async () => {
      await vi.advanceTimersByTimeAsync(10_000);
    });
    vi.useRealTimers();
    expect(screen.queryByText("Not known")).toBeNull();
    expect(screen.getByRole("button", { name: "Start online orders" })).toBeTruthy();
  });

  it("reloads the queue on a timer", async () => {
    vi.useFakeTimers();
    renderPage([]);
    await act(async () => {
      await vi.advanceTimersByTimeAsync(10_000);
    });
    vi.useRealTimers();
    expect(screen.getByText("No online orders waiting")).toBeTruthy();
  });
});
