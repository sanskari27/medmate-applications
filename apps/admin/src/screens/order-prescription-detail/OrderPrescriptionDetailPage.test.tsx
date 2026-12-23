import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import * as orderPrescriptionsApi from "@/store/slices/orderPrescriptions";
import type { StaffOrder } from "@/libs/types/orderPrescriptions";
import { OrderPrescriptionDetailPage } from "./OrderPrescriptionDetailPage";

const orderId = "order-1";

function line(name: string, productId: string, requiresPrescription: boolean) {
  return {
    pharmacyId: "pharm-1",
    productId,
    name,
    image: null,
    qty: 1,
    unitPrice: "10.00",
    lineTotal: "10.00",
    requiresPrescription,
  };
}

function order(overrides: Partial<StaffOrder> = {}): StaffOrder {
  return {
    id: orderId,
    status: "DELIVERED",
    statusNote: null,
    paymentMethod: "UPI",
    deliveryType: "INSTANT",
    couponCode: null,
    prescriptionUploadId: null,
    prescriptionFileName: null,
    prescriptionContentType: null,
    lines: [line("Crocin", "med-1", false)],
    address: null,
    deliveryInstructions: null,
    customer: { accountId: "customer-1", phone: "919800000000", displayName: "Ria" },
    currency: "INR",
    merchandise: "10.00",
    delivery: "0.00",
    discount: "0.00",
    payable: "10.00",
    createdAt: "2026-03-01T10:00:00Z",
    updatedAt: "2026-03-01T10:00:00Z",
    events: [],
    ...overrides,
  };
}

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function blob(type: string) {
  return new Response(new Blob(["bytes"], { type }), {
    status: 200,
    headers: { "content-type": type },
  });
}

function gate() {
  let release: (response: Response) => void = () => {};
  const promise = new Promise<Response>((resolve) => {
    release = resolve;
  });
  return { promise, release: (response: Response) => release(response) };
}

function renderPage() {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[`/order-prescriptions/${orderId}`]}>
        <Routes>
          <Route path="/order-prescriptions/:orderId" element={<OrderPrescriptionDetailPage />} />
          <Route path="/order-prescriptions" element={<div>Order prescriptions</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

function stub(
  body: StaffOrder,
  file: Response | Promise<Response> = blob("image/png"),
  decision?: Response | Promise<Response>,
) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = requestUrl(input);
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      if (url.includes("/file")) return file;
      if (method === "POST" && url.includes("/decision")) return decision ?? json(body);
      return json(body);
    }),
  );
}

function nameDoctor(name: string) {
  fireEvent.change(screen.getByLabelText("Doctor on the prescription"), {
    target: { value: name },
  });
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("OrderPrescriptionDetailPage", () => {
  it("shows the load failure for the order in the route", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("nope", { status: 500 })),
    );
    renderPage();
    expect(await screen.findByText("Could not load this order prescription")).toBeTruthy();
  });

  it("waits until an order id is present", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <OrderPrescriptionDetailPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading order prescription")).toBeTruthy();
  });

  it("shows an order with no customer, address, file, or rx items", async () => {
    stub(
      order({
        customer: null,
        address: null,
        discount: "",
        lines: [line("Vitamin C", "med-1", false)],
      }),
    );
    renderPage();
    expect(await screen.findByText("Unknown")).toBeTruthy();
    expect(screen.getByText("No prescription file on this order.")).toBeTruthy();
    expect(screen.queryByText(/Rx item/)).toBeNull();
    expect(screen.queryByRole("button", { name: "Verify prescription" })).toBeNull();
    fireEvent.click(screen.getByRole("link", { name: "← Order prescriptions" }));
    expect(screen.getByText("Order prescriptions")).toBeTruthy();
  });

  it("shows one rx item, a discount of zero, and delivery details", async () => {
    stub(
      order({
        discount: "0",
        lines: [line("Crocin", "med-1", true)],
        address: {
          label: "Home",
          line1: "12 MG Road",
          line2: "Floor 2",
          landmark: "Near park",
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Neel",
          receiverPhone: "919811111111",
        },
        deliveryInstructions: "Ring the bell",
        customer: null,
        statusNote: "Check the stamp",
      }),
    );
    renderPage();
    expect(await screen.findByText(/1 Rx item$/)).toBeTruthy();
    expect(screen.getAllByText("919811111111").length).toBeGreaterThan(0);
    expect(screen.getByText(/Neel · /)).toBeTruthy();
    expect(screen.getByText(/Floor 2/)).toBeTruthy();
    expect(screen.getByText("Home")).toBeTruthy();
    expect(screen.getByText("Ring the bell")).toBeTruthy();
    expect(screen.getByText("Check the stamp")).toBeTruthy();
    expect(screen.getByText("Rx required")).toBeTruthy();
    expect(screen.queryByText("Discount")).toBeNull();
  });

  it("shows several rx items and ignores a zero-money discount", async () => {
    stub(
      order({
        discount: "0.00",
        customer: { accountId: "customer-1", phone: "919800000000", displayName: null },
        address: {
          label: "",
          line1: "1 Road",
          line2: null,
          landmark: null,
          city: "Bengaluru",
          pincode: "560001",
          receiverName: "Neel",
          receiverPhone: "919822222222",
        },
        lines: [
          line("Crocin", "med-1", true),
          line("Dolo", "med-2", true),
          line("Vitamin C", "med-3", false),
        ],
      }),
    );
    renderPage();
    expect(await screen.findByText(/2 Rx items/)).toBeTruthy();
    expect(screen.getByText(/Neel · /)).toBeTruthy();
    expect(screen.queryByText("Discount")).toBeNull();
  });

  it("shows a real discount and previews image, pdf, and unsupported files", async () => {
    stub(
      order({
        discount: "5.00",
        prescriptionFileName: "rx.png",
        prescriptionContentType: "image/png",
      }),
      blob("image/png"),
    );
    renderPage();
    expect(await screen.findByRole("img", { name: "rx.png" })).toBeTruthy();
    expect(screen.getByText("Discount")).toBeTruthy();
    cleanup();

    stub(
      order({ prescriptionFileName: "rx.pdf", prescriptionContentType: "application/pdf" }),
      blob("application/pdf"),
    );
    renderPage();
    await waitFor(() => {
      expect(document.querySelector("iframe[title='rx.pdf']")).toBeTruthy();
    });
    cleanup();

    stub(
      order({ prescriptionFileName: "rx.txt", prescriptionContentType: "text/plain" }),
      blob("text/plain"),
    );
    renderPage();
    expect(await screen.findByText("This file cannot be previewed.")).toBeTruthy();
  });

  it("shows every page of the prescription", async () => {
    const pages: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/file")) {
          pages.push(url.slice(url.indexOf("/file")));
          return url.endsWith("/file/1") ? blob("application/pdf") : blob("image/png");
        }
        return json(
          order({
            prescriptionFileName: "rx.png",
            prescriptionContentType: "image/png",
            prescriptionPages: 3,
          }),
        );
      }),
    );
    renderPage();
    expect(await screen.findByRole("img", { name: "rx.png, page 1" })).toBeTruthy();
    expect(await screen.findByTitle("rx.png, page 2")).toBeTruthy();
    expect(await screen.findByRole("img", { name: "rx.png, page 3" })).toBeTruthy();
    expect(screen.getByText("Page 2 of 3")).toBeTruthy();
    expect(pages.sort()).toEqual(["/file/0", "/file/1", "/file/2"]);
  });

  it("shows a file read failure and ignores a late response", async () => {
    stub(
      order({ prescriptionFileName: "rx.png", prescriptionContentType: "image/png" }),
      json({ detail: "Missing rx" }, 500),
    );
    renderPage();
    expect(await screen.findByText("Missing rx")).toBeTruthy();
    cleanup();

    vi.spyOn(orderPrescriptionsApi, "readOrderPrescriptionFile").mockImplementation(
      () => (() => ({ unwrap: () => Promise.reject({ nope: true }) })) as never,
    );
    stub(order({ prescriptionFileName: "rx.png", prescriptionContentType: "image/png" }));
    renderPage();
    expect(await screen.findByText("Could not open this file")).toBeTruthy();
    cleanup();
    vi.restoreAllMocks();

    const pending = gate();
    stub(
      order({ prescriptionFileName: "rx.png", prescriptionContentType: "image/png" }),
      pending.promise,
    );
    const view = renderPage();
    expect(await screen.findByText("Opening file")).toBeTruthy();
    view.unmount();
    await act(async () => {
      pending.release(blob("image/png"));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });

    const failed = gate();
    stub(
      order({ prescriptionFileName: "rx.png", prescriptionContentType: "image/png" }),
      failed.promise,
    );
    const again = renderPage();
    expect(await screen.findByText("Opening file")).toBeTruthy();
    again.unmount();
    await act(async () => {
      failed.release(json({ detail: "too late" }, 500));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
  });

  it("verifies and rejects a pending prescription", async () => {
    const posts: string[] = [];
    stub(
      order({
        status: "PRESCRIPTION_PENDING",
        prescriptionFileName: null,
        prescriptionContentType: null,
      }),
      blob("image/png"),
      new Promise(() => {}),
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        if (method === "POST" && url.includes("/decision")) {
          const raw = input instanceof Request ? await input.clone().text() : "";
          posts.push(raw);
          if (raw.includes("reject")) return json({ detail: "Reject failed" }, 500);
          return json(order({ status: "CONFIRMATION_PENDING" }));
        }
        return json(order({ status: "PRESCRIPTION_PENDING" }));
      }),
    );
    renderPage();
    const verify = await screen.findByRole("button", { name: "Verify prescription" });
    const reject = screen.getByRole("button", { name: "Reject" }) as HTMLButtonElement;
    expect(reject.disabled).toBe(true);
    fireEvent.change(screen.getByLabelText("Rejection reason"), {
      target: { value: "  Too blurry  " },
    });
    expect(reject.disabled).toBe(false);
    expect((verify as HTMLButtonElement).disabled).toBe(true);
    nameDoctor("  Dr Rao  ");
    expect((verify as HTMLButtonElement).disabled).toBe(false);
    fireEvent.click(verify);
    expect(await screen.findByText("Confirmation Pending")).toBeTruthy();
    expect(posts.map((raw) => JSON.parse(raw) as unknown)).toEqual([
      { decision: "approve", prescribedBy: "Dr Rao" },
    ]);
    cleanup();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        if (method === "POST") return json({ detail: "Reject failed" }, 500);
        return json(order({ status: "PRESCRIPTION_PENDING" }));
      }),
    );
    renderPage();
    fireEvent.change(await screen.findByLabelText("Rejection reason"), { target: { value: "No" } });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Reject failed")).toBeTruthy();
    cleanup();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        if (method === "POST") return json({ detail: "Approve failed" }, 500);
        return json(order({ status: "PRESCRIPTION_PENDING" }));
      }),
    );
    renderPage();
    const failing = await screen.findByRole("button", { name: "Verify prescription" });
    nameDoctor("Dr Rao");
    fireEvent.click(failing);
    expect(await screen.findByText("Approve failed")).toBeTruthy();
    cleanup();

    vi.spyOn(orderPrescriptionsApi, "decideOrderPrescription").mockImplementation(
      () => (() => ({ error: { message: "bad" }, payload: { nope: true } })) as never,
    );
    stub(order({ status: "PRESCRIPTION_PENDING" }));
    renderPage();
    fireEvent.change(await screen.findByLabelText("Rejection reason"), { target: { value: "No" } });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Could not reject this prescription")).toBeTruthy();
    cleanup();

    renderPage();
    const broken = await screen.findByRole("button", { name: "Verify prescription" });
    nameDoctor("Dr Rao");
    fireEvent.click(broken);
    expect(await screen.findByText("Could not verify this prescription")).toBeTruthy();
  });

  it("rejects a pending prescription successfully", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        if (method === "POST") {
          return json(order({ status: "CANCELLED", statusNote: "Rejected" }));
        }
        if (url.includes("/file")) return blob("image/png");
        return json(order({ status: "PRESCRIPTION_PENDING" }));
      }),
    );
    renderPage();
    fireEvent.change(await screen.findByLabelText("Rejection reason"), {
      target: { value: "No stamp" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Rejected")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Verify prescription" })).toBeNull();
  });
});
