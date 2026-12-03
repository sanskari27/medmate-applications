import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/app/store";
import { SESSION_STORAGE_KEY } from "@/constants";
import type { Session } from "@/types";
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
        if (url.includes("status=pending")) {
          return json({ riders: [pending], page: 1, size: 25, total: 1 });
        }
        return json({ riders: [], page: 1, size: 25, total: 0 });
      }),
    );

    renderPage();
    expect(await screen.findByRole("link", { name: "Asha" })).toBeTruthy();
    expect(screen.getByText("Delivery partner")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Asha" }));
    expect(await screen.findByText("Opened rider-1")).toBeTruthy();
  });

  it("shows an empty queue", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ riders: [], page: 1, size: 25, total: 0 })),
    );
    renderPage();
    expect(await screen.findByText("No riders are waiting.")).toBeTruthy();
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
});
