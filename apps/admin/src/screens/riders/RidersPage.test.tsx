import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation, useNavigate, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { within } from "@testing-library/react";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { RidersPage } from "./RidersPage";
import { totalWhy } from "../../../test-page";
import { rightsOf } from "../../../test-rights";

const stored: Session = {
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
  bankChangedAt: null,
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
  const navigate = useNavigate();
  return (
    <button type="button" onClick={() => navigate(-1)}>
      Opened {accountId}
    </button>
  );
}

function Address() {
  return <output>{useLocation().search}</output>;
}

function renderPage(role = "compliance", path = "/riders") {
  const session = { ...stored, account: { ...stored.account, rights: rightsOf(role) } };
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Address />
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
    expect(await screen.findByText("No riders yet")).toBeTruthy();
  });

  // 03 APR-7
  it("says since when a rider with new bank details waits for a call", async () => {
    vi.useFakeTimers({ toFake: ["Date"], now: new Date("2026-12-24T10:00:00Z") });
    const held = { ...pending, bankChangedAt: "2026-12-24T07:00:00Z" };
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ riders: [held], page: 1, size: 25, total: 1 })),
    );
    renderPage("finance", "/riders?status=bank_hold");
    const row = (await screen.findByRole("link", { name: "Asha" })).closest("tr")!;
    expect(screen.getByRole("columnheader", { name: "Bank details changed" })).toBeTruthy();
    const times = [...row.querySelectorAll("time")].map((time) => time.dateTime);
    expect(times).toEqual([held.bankChangedAt, held.bankChangedAt]);
    vi.useRealTimers();
  });

  // 03 APR-1: rider rates change only with a second person.
  it("sends partner pay rates for approval and clears a blank amount", async () => {
    let approvalId: string | null = null;
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = requestUrl(input);
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      if (url.includes("/approvals/why")) return json(totalWhy);
      if (url.includes("rider-work-rates")) {
        if (method === "POST") {
          approvalId = "request-1";
          return json({
            id: "request-1",
            title: "Change the rider rates",
            expiresAt: "2026-12-23T10:00:00Z",
            runsAt: null,
          });
        }
        return json({
          perOrderRupees: "25.00",
          perKmRupees: null,
          dailyBonuses: [{ orderCount: 8, bonusRupees: "50.00" }],
          approvalId,
          mine: true,
        });
      }
      return json({ riders: [pending], page: 1, size: 25, total: 1 });
    });
    vi.stubGlobal("fetch", fetchMock);

    renderPage("finance");
    // The list comes first. The rates open on demand.
    const toggle = await screen.findByRole("button", { name: "Partner pay rates" });
    expect(toggle.getAttribute("aria-expanded")).toBe("false");
    expect(screen.queryByLabelText("Per kilometre rupees")).toBeNull();
    fireEvent.click(toggle);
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
    fireEvent.click(screen.getByRole("button", { name: "Send for approval" }));
    // Money changes only after the person saw the old and the new values.
    const dialog = await screen.findByRole("dialog", {
      name: "Send new partner pay rates for approval?",
    });
    expect(within(dialog).getByText("Now ₹25.00. New ₹25.")).toBeTruthy();
    expect(within(dialog).getByText("Now Not set. New ₹6.")).toBeTruthy();
    expect(
      within(dialog).getByText("Now 8 orders: ₹50.00. New 8 orders: ₹80, 15 orders: ₹200."),
    ).toBeTruthy();
    expect(within(dialog).getByText(/^An admin decides this\./)).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText("Reason"), { target: { value: "New year" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Send for approval" }));
    expect(await screen.findByText(/was sent for approval\. If nobody decides it by/)).toBeTruthy();
    // The rates of now show again, and nobody can send a second request.
    expect(await screen.findByText(/New rates wait for approval/)).toBeTruthy();
    expect(screen.getByLabelText("Per kilometre rupees")).toHaveProperty("value", "");
    expect(screen.queryByRole("button", { name: "Send for approval" })).toBeNull();
    expect(screen.getByRole("link", { name: "Open request" })).toBeTruthy();
    const saveCall = fetchMock.mock.calls.find(([input, init]) => {
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      return requestUrl(input).includes("rider-work-rates/approval") && method === "POST";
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
      reason: "New year",
    });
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

    // The menu entry "Directory" has no status, and that means every rider.
    renderPage();
    expect(await screen.findByRole("link", { name: "Asha" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "All" }).getAttribute("aria-pressed")).toBe("true");
    expect(fetchMock.mock.calls.some(([input]) => requestUrl(input).includes("status="))).toBe(
      false,
    );
    fireEvent.click(screen.getByRole("button", { name: "Approved" }));
    expect(await screen.findByRole("link", { name: "Approved Asha" })).toBeTruthy();
    expect(
      fetchMock.mock.calls.some(([input]) => requestUrl(input).includes("status=approved")),
    ).toBe(true);
    // 04 AC-5: the filter is in the address and is still there after going back.
    expect(document.querySelector("output")!.textContent).toBe("?status=approved");
    fireEvent.click(screen.getByRole("link", { name: "Approved Asha" }));
    fireEvent.click(screen.getByRole("button", { name: "Opened rider-1" }));
    expect(await screen.findByRole("link", { name: "Approved Asha" })).toBeTruthy();
    expect(document.querySelector("output")!.textContent).toBe("?status=approved");
  });

  it("shows the applications queue with the waiting time and refreshes it", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const fetchMock = vi.fn(async () => json({ riders: [pending], page: 1, size: 25, total: 1 }));
    vi.stubGlobal("fetch", fetchMock);
    renderPage("compliance", "/riders?status=pending");
    expect(await screen.findByRole("columnheader", { name: "Waiting for" })).toBeTruthy();
    const before = fetchMock.mock.calls.length;
    await act(() => vi.advanceTimersByTimeAsync(30_000));
    expect(fetchMock.mock.calls.length).toBeGreaterThan(before);
    vi.useRealTimers();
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
    expect(await screen.findByText("No rider is waiting")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Incomplete" }));
    expect(await screen.findByText("Riders are down")).toBeTruthy();
  });

  it("keeps typed pay rates when the rates are closed and opened again", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) =>
        requestUrl(input).includes("rider-work-rates")
          ? json({ perOrderRupees: "25.00", perKmRupees: null, dailyBonuses: [] })
          : json({ riders: [pending], page: 1, size: 25, total: 1 }),
      ),
    );
    renderPage("finance");
    const toggle = await screen.findByRole("button", { name: "Partner pay rates" });
    fireEvent.click(toggle);
    fireEvent.change(await screen.findByLabelText("Per order rupees"), { target: { value: "31" } });
    fireEvent.click(toggle);
    expect(screen.queryByRole("heading", { name: "Partner pay rates" })).toBeNull();
    fireEvent.click(toggle);
    expect(screen.getByRole("heading", { name: "Partner pay rates" })).toBeTruthy();
    expect(screen.getByLabelText("Per order rupees")).toHaveProperty("value", "31");
  });
});
