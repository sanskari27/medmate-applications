import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { signInAs } from "../../../test-rights";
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

function Arrived() {
  const state = useLocation().state as { notice?: string } | null;
  return <div>List page. {state?.notice}</div>;
}

function renderPage(path = `/order-prescriptions/${orderId}`) {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/order-prescriptions/:orderId" element={<OrderPrescriptionDetailPage />} />
          <Route path="/order-prescriptions" element={<Arrived />} />
          <Route path="/bare" element={<OrderPrescriptionDetailPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

function stub(
  body: StaffOrder,
  file: () => Response = () => blob("image/png"),
  decide: (raw: string) => Response = () => json(body),
  waiting: string[] = [],
) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const url = requestUrl(input);
    if (url.includes("/file")) return file();
    if (url.includes("/decision")) return decide(await (input as Request).clone().text());
    if (url.includes("status=pending")) return json({ orders: waiting.map((id) => ({ id })) });
    return json({ ...body, id: url.split("/").pop()! });
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

const PENDING = order({ status: "PRESCRIPTION_PENDING" });

const ADDRESS = {
  label: "",
  line1: "1 Road",
  line2: null,
  landmark: null,
  city: "Bengaluru",
  pincode: "560001",
  receiverName: "Neel",
  receiverPhone: "919822222222",
};

async function openDialog(button: string) {
  fireEvent.click(await screen.findByRole("button", { name: button }));
  return within(screen.getByRole("dialog", { hidden: true }));
}

function type(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

describe("OrderPrescriptionDetailPage", () => {
  it("shows the load failure for the order in the route", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("nope", { status: 500 })),
    );
    renderPage();
    expect(await screen.findByText("Could not load this order prescription")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Try again" })).toBeTruthy();
  });

  it("waits until an order id is present", () => {
    const fetchMock = stub(order());
    renderPage("/bare");
    expect(screen.getByText("Loading order prescription")).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("shows an order with no customer, address, file, or rx items", async () => {
    stub(order({ customer: null, address: null, discount: "" }));
    renderPage();
    expect(await screen.findByText("Prescription of an unknown customer")).toBeTruthy();
    expect(screen.getByText("No prescription file on this order.")).toBeTruthy();
    expect(screen.queryByText(/Rx item/)).toBeNull();
    expect(screen.queryByRole("button", { name: "Verify prescription" })).toBeNull();
    fireEvent.click(screen.getByRole("link", { name: "Order prescriptions" }));
    expect(screen.getByText("List page.")).toBeTruthy();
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
    expect(screen.getAllByText("Neel").length).toBeGreaterThan(0);
    expect(screen.getByText(/Floor 2/)).toBeTruthy();
    expect(screen.getByText("Home")).toBeTruthy();
    expect(screen.getByText("Ring the bell")).toBeTruthy();
    expect(screen.getByText("Status note: Check the stamp")).toBeTruthy();
    expect(screen.getByText("Rx required")).toBeTruthy();
    expect(screen.queryByText("Discount")).toBeNull();
  });

  it("shows several rx items and ignores a zero-money discount", async () => {
    stub(
      order({
        customer: { accountId: "customer-1", phone: "919800000000", displayName: null },
        lines: [line("Crocin", "med-1", true), line("Dolo", "med-2", true)],
      }),
    );
    renderPage();
    expect(await screen.findByText(/2 Rx items/)).toBeTruthy();
    expect(screen.queryByText("Discount")).toBeNull();
  });

  // 04 rule 2
  it("links to the order only with the right to read orders", async () => {
    stub(order());
    renderPage();
    expect(await screen.findByText(/^Order ORDER1$/)).toBeTruthy();
    expect(screen.queryByRole("link", { name: "Order ORDER1" })).toBeNull();
    cleanup();
    signInAs("admin");
    renderPage();
    const link = await screen.findByRole("link", { name: "Order ORDER1" });
    expect(link.getAttribute("href")).toBe("/orders/order-1");
  });

  it("shows a real discount and previews image and pdf files", async () => {
    stub(
      order({
        discount: "5.00",
        prescriptionFileName: "rx.png",
        prescriptionContentType: "image/png",
      }),
    );
    renderPage();
    expect(await screen.findByRole("img", { name: "rx.png" })).toBeTruthy();
    expect(screen.getByText("Discount")).toBeTruthy();
    cleanup();

    stub(
      order({ prescriptionFileName: "rx.pdf", prescriptionContentType: "application/pdf" }),
      () => blob("application/pdf"),
    );
    renderPage();
    await waitFor(() => {
      expect(document.querySelector("iframe[title='rx.pdf']")).toBeTruthy();
    });
  });

  it("shows every page of the prescription and a read failure", async () => {
    stub(
      order({
        prescriptionFileName: "rx.png",
        prescriptionContentType: "image/png",
        prescriptionPages: 2,
      }),
    );
    renderPage();
    expect(await screen.findByRole("img", { name: "rx.png, page 1" })).toBeTruthy();
    expect(await screen.findByRole("img", { name: "rx.png, page 2" })).toBeTruthy();
    expect(screen.getByText("Page 2 of 2")).toBeTruthy();
    cleanup();

    stub(order({ prescriptionFileName: "rx.png", prescriptionContentType: "image/png" }), () =>
      json({ detail: "Missing rx" }, 500),
    );
    renderPage();
    expect(await screen.findByText("Missing rx")).toBeTruthy();
  });

  // 04 rule 3
  it("verifies with the doctor's name and opens the next item", async () => {
    const posts: unknown[] = [];
    stub(
      PENDING,
      undefined,
      (raw) => {
        posts.push(JSON.parse(raw));
        return json(order({ status: "CONFIRMATION_PENDING" }));
      },
      [orderId, "order-2"],
    );
    renderPage();
    const dialog = await openDialog("Verify prescription");
    expect(dialog.getByText(/order of ₹10.00 for Ria|order of ₹10 for Ria/)).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Verify and forward", hidden: true }));
    expect(dialog.getByRole("alert", { hidden: true }).textContent).toContain(
      "Write the doctor's name first.",
    );
    expect(posts).toEqual([]);
    type("Doctor on the prescription", "  Dr Rao  ");
    fireEvent.click(dialog.getByRole("button", { name: "Verify and forward", hidden: true }));
    expect(
      await screen.findByText(
        "The prescription of 919800000000 is verified. This is the next one.",
      ),
    ).toBeTruthy();
    expect(posts).toEqual([{ decision: "approve", prescribedBy: "Dr Rao" }]);
    expect(document.querySelector("dialog")).toBeNull();
  });

  // 04 rule 7
  it("rejects apart from the next step, keeps a failed reason, then returns to the list", async () => {
    let fail = true;
    const posts: unknown[] = [];
    stub(PENDING, undefined, (raw) => {
      posts.push(JSON.parse(raw));
      return fail ? json({ detail: "Reject failed" }, 500) : json(order({ status: "CANCELLED" }));
    });
    renderPage();
    await screen.findByRole("button", { name: "Verify prescription" });
    expect(
      within(screen.getByRole("group", { name: "Actions" })).getByRole("button", {
        name: "Reject",
      }).parentElement!.className,
    ).toContain("ml-auto");
    const dialog = await openDialog("Reject");
    fireEvent.click(dialog.getByRole("button", { name: "Reject prescription", hidden: true }));
    expect(posts).toEqual([]);
    type("Rejection reason", "  Too blurry  ");
    expect(dialog.getByRole("textbox", { hidden: true }).getAttribute("maxLength")).toBe("240");
    fireEvent.click(dialog.getByRole("button", { name: "Reject prescription", hidden: true }));
    expect(await dialog.findByText("Reject failed")).toBeTruthy();
    fail = false;
    fireEvent.click(dialog.getByRole("button", { name: "Reject prescription", hidden: true }));
    expect(
      await screen.findByText("List page. The prescription of 919800000000 is rejected."),
    ).toBeTruthy();
    expect(posts[1]).toEqual({ decision: "reject", reason: "Too blurry" });
  });

  it("closes a dialog without deciding", async () => {
    stub(PENDING);
    renderPage();
    const dialog = await openDialog("Verify prescription");
    fireEvent.click(dialog.getByRole("button", { name: "Go back", hidden: true }));
    expect(document.querySelector("dialog")).toBeNull();
  });

  it("names the receiver, or the customer in general, in a decision", async () => {
    stub(order({ status: "PRESCRIPTION_PENDING", customer: null, address: null }));
    renderPage();
    let dialog = await openDialog("Reject");
    expect(dialog.getByText(/for the customer\./)).toBeTruthy();
    cleanup();
    stub(
      order({
        status: "PRESCRIPTION_PENDING",
        customer: null,
        address: { ...ADDRESS, receiverName: "Neel" },
      }),
    );
    renderPage();
    dialog = await openDialog("Reject");
    expect(dialog.getByText(/for Neel\./)).toBeTruthy();
  });

  it("keeps the dialog open with the reason when a verify is refused, and moves nowhere", async () => {
    const posts: unknown[] = [];
    stub(
      PENDING,
      undefined,
      (raw) => {
        posts.push(JSON.parse(raw));
        return json({ detail: "Another person decided this prescription" }, 409);
      },
      [orderId, "order-2"],
    );
    renderPage();
    const dialog = await openDialog("Verify prescription");
    type("Doctor on the prescription", "Dr Rao");
    fireEvent.click(dialog.getByRole("button", { name: "Verify and forward", hidden: true }));
    expect(await dialog.findByText("Another person decided this prescription")).toBeTruthy();
    expect(posts).toHaveLength(1);
    expect((screen.getByLabelText("Doctor on the prescription") as HTMLInputElement).value).toBe(
      "Dr Rao",
    );
    expect(screen.queryByText(/is verified/)).toBeNull();
    const asked = vi.mocked(fetch).mock.calls.map(([input]) => requestUrl(input));
    expect(asked.some((url) => url.includes("status=pending"))).toBe(false);
  });
});
