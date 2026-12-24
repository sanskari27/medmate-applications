import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import type { MedicineRequestDetail } from "@/libs/types/medicineRequests";
import { MedicineRequestDetailPage } from "./MedicineRequestDetailPage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "staff",
    phone: "+919876543210",
    displayName: "Pia",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: ["pharmacist"],
    permissions: [],
    pinSetupRequired: false,
  },
};

const request: MedicineRequestDetail = {
  id: "rq-1",
  customerPhone: "+919811111111",
  name: "Thyronorm 50",
  qty: 2,
  prescription: "unsure",
  timing: "asap",
  neededAt: null,
  status: "pending",
  createdAt: "2026-11-20T10:00:00Z",
  reviewedAt: null,
  accountId: "customer-1",
  details: null,
  prescriptionUploadId: null,
  addressId: null,
  addressLine: "",
  phone: "+919811111111",
  note: null,
  rejectionReason: null,
  productId: null,
  productName: null,
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function Arrived() {
  const state = useLocation().state as { notice?: string } | null;
  return <div>List page. {state?.notice}</div>;
}

function renderAt(path = "/medicine-requests/rq-1") {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/medicine-requests/:requestId" element={<MedicineRequestDetailPage />} />
          <Route path="/medicine-requests" element={<Arrived />} />
          <Route path="/bare" element={<MedicineRequestDetailPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

function stub(
  body: MedicineRequestDetail,
  decide: () => Response = () => json(body),
  waiting: string[] = [],
) {
  const posts: unknown[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const sent = input as Request;
    if (sent.url.includes("/decision")) {
      posts.push(await sent.clone().json());
      return decide();
    }
    if (sent.url.includes("status=pending")) {
      return json({ requests: waiting.map((id) => ({ id })) });
    }
    return json({ ...body, id: sent.url.split("/").pop() });
  });
  vi.stubGlobal("fetch", fetchMock);
  return { fetchMock, posts };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

function type(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

function fillForm() {
  type("Product id", " DR1 ");
  type("Expiry", "2026-12-31");
}

describe("MedicineRequestDetailPage", () => {
  it("waits without an id", () => {
    const { fetchMock } = stub(request);
    renderAt("/bare");
    expect(screen.getByText("Loading request")).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("shows the load failure", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Request not found" }, 404)),
    );
    renderAt();
    expect(await screen.findByText("Request not found")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Try again" })).toBeTruthy();
  });

  it("shows the attached medicine and no actions once completed", async () => {
    stub({
      ...request,
      status: "completed",
      timing: "scheduled",
      neededAt: "2026-12-01T10:00:00Z",
      productName: "Thyronorm",
    });
    renderAt();
    expect(await screen.findByText("Thyronorm · 2")).toBeTruthy();
    expect(screen.getByText("Rx unsure")).toBeTruthy();
    expect(screen.getByText("Scheduled")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Complete" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Reject" })).toBeNull();
  });

  it("shows why a request was rejected", async () => {
    stub({ ...request, status: "rejected", rejectionReason: "Not stocked" });
    renderAt();
    expect(await screen.findByText("Rejection reason: Not stocked")).toBeTruthy();
  });

  // 04 rule 3
  it("completes, keeps a failure on the page, then opens the next request", async () => {
    let fail = true;
    const { posts } = stub(
      request,
      () => (fail ? json({ detail: "Could not complete this request" }, 500) : json(request)),
      ["rq-1", "rq-2"],
    );
    renderAt();
    await screen.findByRole("button", { name: "Complete" });
    fillForm();
    fireEvent.click(screen.getByRole("button", { name: "Complete" }));
    expect(await screen.findByText("Could not complete this request")).toBeTruthy();
    fail = false;
    fireEvent.click(screen.getByRole("button", { name: "Complete" }));
    expect(
      await screen.findByText("The request for Thyronorm 50 is completed. This is the next one."),
    ).toBeTruthy();
    expect(posts[1]).toEqual({ decision: "complete", productId: "DR1", expiresOn: "2026-12-31" });
  });

  // 04 rule 7
  it("rejects in a dialog with a reason and returns to the list", async () => {
    let fail = true;
    const { posts } = stub(request, () =>
      fail ? json({ detail: "Could not reject this request" }, 500) : json(request),
    );
    renderAt();
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    fireEvent.click(
      within(screen.getByRole("dialog", { hidden: true })).getByRole("button", {
        name: "Go back",
        hidden: true,
      }),
    );
    expect(document.querySelector("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    const dialog = within(screen.getByRole("dialog", { hidden: true }));
    fireEvent.click(dialog.getByRole("button", { name: "Reject request", hidden: true }));
    expect(posts).toEqual([]);
    type("Rejection reason", " Not stocked ");
    fireEvent.click(dialog.getByRole("button", { name: "Reject request", hidden: true }));
    expect(await dialog.findByText("Could not reject this request")).toBeTruthy();
    fail = false;
    fireEvent.click(dialog.getByRole("button", { name: "Reject request", hidden: true }));
    expect(
      await screen.findByText("List page. The request for Thyronorm 50 is rejected."),
    ).toBeTruthy();
    expect(posts[1]).toEqual({ decision: "reject", reason: "Not stocked" });
  });

  it("completes only with the button, not with Enter from a barcode scanner", async () => {
    const { posts } = stub(request);
    renderAt();
    await screen.findByLabelText("Product id");
    fillForm();
    const field = screen.getByLabelText("Product id") as HTMLInputElement;
    expect(field.form).toBeNull();
    fireEvent.keyDown(field, { key: "Enter" });
    expect(posts).toEqual([]);
  });
});
