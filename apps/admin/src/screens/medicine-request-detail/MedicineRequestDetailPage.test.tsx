import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import type { MedicineRequestDetail, MedicineRequestSummary } from "@/libs/types/medicineRequests";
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

const summary: MedicineRequestSummary = {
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
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderAt(path = "/medicine-requests/rq-1") {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/medicine-requests/:requestId" element={<MedicineRequestDetailPage />} />
          <Route path="/bare" element={<MedicineRequestDetailPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("MedicineRequestDetailPage", () => {
  it("waits without an id, then says when the request is missing", async () => {
    const fetchMock = vi.fn(async () => json({ requests: [] }));
    vi.stubGlobal("fetch", fetchMock);
    renderAt("/bare");
    expect(screen.getByText("Loading request")).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
    cleanup();
    renderAt();
    expect(await screen.findByText("This request is not in the list.")).toBeTruthy();
  });

  it("shows the load failure", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load this request" }, 500)),
    );
    renderAt();
    expect(await screen.findByText("Could not load this request")).toBeTruthy();
  });

  it("completes and rejects a listed request", async () => {
    const scheduled: MedicineRequestSummary = {
      ...summary,
      timing: "scheduled",
      neededAt: "2026-12-01T10:00:00Z",
    };
    const completed: MedicineRequestDetail = {
      ...scheduled,
      accountId: "customer-1",
      details: null,
      prescriptionUploadId: null,
      addressId: null,
      addressLine: "",
      phone: scheduled.customerPhone,
      note: null,
      rejectionReason: null,
      productId: "DR1",
      productName: "Thyronorm",
      status: "completed",
    };
    const rejected: MedicineRequestDetail = {
      ...completed,
      status: "rejected",
      productId: null,
      productName: null,
      rejectionReason: "Not stocked",
    };
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const method = input instanceof Request ? input.method : "GET";
      if (method === "POST") return json(completed);
      return json({ requests: [scheduled] });
    });
    vi.stubGlobal("fetch", fetchMock);
    renderAt();
    expect(await screen.findByText(/Thyronorm 50/)).toBeTruthy();
    expect(screen.getByText(/Rx unsure/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Product id"), { target: { value: "DR1" } });
    fireEvent.change(screen.getByLabelText("Expiry"), { target: { value: "2026-12-31" } });
    fireEvent.click(screen.getByRole("button", { name: "Complete" }));
    expect(await screen.findByText(/Thyronorm · 2/)).toBeTruthy();
    cleanup();

    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const method = input instanceof Request ? input.method : "GET";
      if (method === "POST") return json({ detail: "Could not complete this request" }, 500);
      return json({ requests: [summary] });
    });
    renderAt();
    fireEvent.change(await screen.findByLabelText("Product id"), { target: { value: "DR1" } });
    fireEvent.change(screen.getByLabelText("Expiry"), { target: { value: "2026-12-31" } });
    fireEvent.click(screen.getByRole("button", { name: "Complete" }));
    expect(await screen.findByText("Could not complete this request")).toBeTruthy();
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const method = input instanceof Request ? input.method : "GET";
      if (method === "POST") return json({ detail: "Could not reject this request" }, 500);
      return json({ requests: [summary] });
    });
    fireEvent.change(screen.getByLabelText("Rejection reason"), {
      target: { value: "Not stocked" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Could not reject this request")).toBeTruthy();
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      if (input instanceof Request && input.method === "POST") return json(rejected);
      return json({ requests: [summary] });
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Not stocked")).toBeTruthy();
  });
});
