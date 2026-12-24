import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { MedicineRequestsPage } from "./MedicineRequestsPage";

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

const pending = {
  id: "rq-1",
  customerPhone: "+919811111111",
  name: "Thyronorm 50",
  qty: 1,
  prescription: "unsure",
  timing: "asap",
  neededAt: null,
  status: "pending",
  createdAt: "2026-11-20T10:00:00Z",
  reviewedAt: null,
};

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

function Opened() {
  const { requestId } = useParams();
  return <div>Opened {requestId}</div>;
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/medicine-requests"]}>
        <Routes>
          <Route path="/medicine-requests" element={<MedicineRequestsPage />} />
          <Route path="/medicine-requests/:requestId" element={<Opened />} />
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

describe("MedicineRequestsPage", () => {
  it("lists a pending request and opens it", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/medicine-requests")) return json({ requests: [pending] });
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderPage();
    expect(await screen.findByRole("link", { name: "Thyronorm 50" })).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Thyronorm 50" }).closest("tr")!);
    expect(await screen.findByText("Opened rq-1")).toBeTruthy();
  });

  it("shows the empty pending queue", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ requests: [] })),
    );
    renderPage();
    expect(await screen.findByText("No requests are waiting")).toBeTruthy();
  });

  // 04 AC-5
  it("counts two requests, an empty filter, and a failed load", async () => {
    const second = { ...pending, id: "rq-2", name: "Crocin" };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (!url.includes("status=")) return json({ detail: "Requests are down" }, 500);
        if (url.includes("status=completed")) return json({ requests: [], total: 0 });
        return json({ requests: [pending, { ...second, status: "completed" }], total: 2 });
      }),
    );
    renderPage();
    expect(await screen.findByText("2 requests")).toBeTruthy();
    expect(screen.getByText("—")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Completed" }));
    expect(await screen.findByText("No requests here")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    expect(await screen.findByText(/Requests are down/)).toBeTruthy();
  });
});
