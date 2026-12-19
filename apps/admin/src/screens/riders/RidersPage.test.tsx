import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { RidersPage } from "./RidersPage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "staff",
    phone: "+919876543210",
    displayName: "Nia",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: ["compliance"],
    permissions: [],
    pinSetupRequired: false,
  },
};

const pending = {
  accountId: "rider-1",
  phone: "+919811111111",
  name: "Asha",
  partnerType: "DELIVERY_PARTNER",
  verificationStatus: "pending",
  submittedAt: "2026-11-20T10:00:00Z",
  completedOrders: 4,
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
  const { accountId } = useParams();
  return <div>Opened {accountId}</div>;
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/riders"]}>
        <Routes>
          <Route path="/riders" element={<RidersPage />} />
          <Route path="/riders/:accountId" element={<Opened />} />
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

describe("RidersPage", () => {
  it("lists a pending rider and opens it", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("status=")) {
          return json({ riders: [], page: 1, size: 25, total: 0 });
        }
        return json({ riders: [pending], page: 1, size: 25, total: 1 });
      }),
    );

    renderPage();
    expect(await screen.findByRole("link", { name: "Asha" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Orders" })).toBeTruthy();
    expect(screen.getByText("4")).toBeTruthy();
    expect(screen.getByText("Delivery partner")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Asha" }).closest("tr")!);
    expect(await screen.findByText("Opened rider-1")).toBeTruthy();
  });

  it("shows an empty queue", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ riders: [], page: 1, size: 25, total: 0 })),
    );
    renderPage();
    expect(await screen.findByText("No riders yet.")).toBeTruthy();
  });

  it("saves partner pay rates and clears a blank amount", async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = requestUrl(input);
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      if (url.includes("rider-work-rates")) {
        if (method === "PUT") {
          const raw = init?.body ?? (input instanceof Request ? await input.clone().text() : "");
          return json(JSON.parse(String(raw)));
        }
        return json({
          perOrderRupees: "25.00",
          perKmRupees: null,
          dailyBonuses: [{ orderCount: 8, bonusRupees: "50.00" }],
        });
      }
      return json({ riders: [pending], page: 1, size: 25, total: 1 });
    });
    vi.stubGlobal("fetch", fetchMock);

    renderPage();
    expect(await screen.findByDisplayValue("25")).toBeTruthy();
    expect(screen.getByLabelText("Per kilometre rupees")).toHaveProperty("value", "");
    expect(screen.getByLabelText("Orders for stage 1")).toHaveProperty("value", "8");
    fireEvent.change(screen.getByLabelText("Per kilometre rupees"), { target: { value: "6" } });
    fireEvent.change(screen.getByLabelText("Bonus rupees for stage 1"), {
      target: { value: "80" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Add stage" }));
    fireEvent.change(screen.getByLabelText("Orders for stage 2"), { target: { value: "15" } });
    fireEvent.change(screen.getByLabelText("Bonus rupees for stage 2"), {
      target: { value: "200" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Save rates" }));
    expect(await screen.findByText("Rates saved")).toBeTruthy();
    const saveCall = fetchMock.mock.calls.find(([input, init]) => {
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      return requestUrl(input).includes("rider-work-rates") && method === "PUT";
    });
    const raw =
      saveCall?.[1]?.body ??
      (saveCall?.[0] instanceof Request ? await saveCall[0].clone().text() : "");
    expect(JSON.parse(String(raw))).toEqual({
      perOrderRupees: "25",
      perKmRupees: "6",
      dailyBonuses: [
        { orderCount: 8, bonusRupees: "80" },
        { orderCount: 15, bonusRupees: "200" },
      ],
    });

    fireEvent.change(screen.getByLabelText("Orders for stage 1"), { target: { value: "nope" } });
    fireEvent.click(screen.getByRole("button", { name: "Save rates" }));
    expect(await screen.findByText(/order count/)).toBeTruthy();
  });

  it("loads another status when the filter changes", async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      if (url.includes("status=approved")) {
        return json({
          riders: [{ ...pending, verificationStatus: "approved", name: "Approved Asha" }],
          page: 1,
          size: 25,
          total: 1,
        });
      }
      return json({ riders: [pending], page: 1, size: 25, total: 1 });
    });
    vi.stubGlobal("fetch", fetchMock);

    renderPage();
    expect(await screen.findByRole("link", { name: "Asha" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Approved" }));
    expect(await screen.findByRole("link", { name: "Approved Asha" })).toBeTruthy();
    expect(
      fetchMock.mock.calls.some(([input]) => requestUrl(input).includes("status=approved")),
    ).toBe(true);
  });

  it("uses a placeholder name, a missing date, and a failed filter", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("rider-work-rates")) return json({ detail: "no" }, 500);
        if (url.includes("status=incomplete")) return json({ detail: "Riders are down" }, 500);
        if (url.includes("status=pending")) return json({ riders: [], total: 0 });
        return json({
          riders: [{ ...pending, name: "  ", submittedAt: null }],
          total: 1,
        });
      }),
    );
    renderPage();
    expect(await screen.findByRole("link", { name: "Rider" })).toBeTruthy();
    expect(screen.getByText("—")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Pending" }));
    expect(await screen.findByText("No riders are waiting.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Incomplete" }));
    expect(await screen.findByText("Riders are down")).toBeTruthy();
  });
});
