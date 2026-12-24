import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { LeadsPage } from "./LeadsPage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "admin",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const ada = {
  id: "lead-1",
  site: "nammamedmate",
  type: "contact",
  status: "new",
  name: "Ada",
  phone: null,
  email: "ada@example.com",
  createdAt: "2026-11-14T08:00:00Z",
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
  const { leadId } = useParams();
  return <div>Opened {leadId}</div>;
}

function Where() {
  return <div data-testid="where">{useLocation().search}</div>;
}

function renderPage(at = "/leads") {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[at]}>
        <Where />
        <Routes>
          <Route path="/leads" element={<LeadsPage />} />
          <Route path="/leads/:leadId" element={<Opened />} />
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

describe("LeadsPage", () => {
  it("filters the list, pages it, and opens a row", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        urls.push(url);
        if (!url.includes("/api/v1/leads")) return json({ detail: "Not found" }, 404);
        if (url.includes("page=2")) {
          return json({ leads: [ada], page: 2, size: 25, total: 30 });
        }
        if (url.includes("status=contacted")) {
          return json({
            leads: [{ ...ada, id: "lead-2", name: "Nia", status: "contacted" }],
            page: 1,
            size: 25,
            total: 1,
          });
        }
        return json({
          leads: [ada, { ...ada, id: "lead-2", name: "Nia", status: "contacted" }],
          page: 1,
          size: 25,
          total: 30,
        });
      }),
    );

    renderPage();
    expect(await screen.findByRole("link", { name: "Ada" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "Nia" })).toBeTruthy();
    expect(screen.getByText("30 leads")).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Waiting for" })).toBeTruthy();
    expect(urls[0]).toContain("status=new");
    expect(urls[0]).toContain("size=25");

    fireEvent.click(screen.getByRole("button", { name: "Contacted" }));
    await waitFor(() => {
      expect(screen.queryByRole("link", { name: "Ada" })).toBeNull();
    });
    expect(screen.getByRole("link", { name: "Nia" })).toBeTruthy();

    // 04 AC-5
    fireEvent.change(screen.getByLabelText("Site"), { target: { value: "nammamedmate" } });
    fireEvent.change(screen.getByLabelText("Form"), { target: { value: "contact" } });
    await waitFor(() => {
      expect(
        urls.some((url) => url.includes("site=nammamedmate") && url.includes("type=contact")),
      ).toBe(true);
    });
    expect(screen.getByTestId("where").textContent).toBe(
      "?status=contacted&site=nammamedmate&type=contact",
    );

    fireEvent.click(screen.getByRole("button", { name: "All" }));
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    // The status is the main tab, not a filter.
    expect(screen.getByTestId("where").textContent).toBe("?status=all");
    fireEvent.click(await screen.findByRole("button", { name: "Next" }));
    await waitFor(() => {
      expect(urls.some((url) => url.includes("page=2"))).toBe(true);
    });
    expect(screen.getByTestId("where").textContent).toBe("?status=all&page=2");

    fireEvent.click(await screen.findByRole("link", { name: "Ada" }));
    expect(await screen.findByText("Opened lead-1")).toBeTruthy();
  });

  it("asks for every status on the All tab", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        urls.push(requestUrl(input));
        return json({ leads: [], page: 1, size: 25, total: 0 });
      }),
    );
    renderPage("/leads?status=all");
    expect(await screen.findByText("No leads here")).toBeTruthy();
    expect(urls[0]).not.toContain("status=");
  });

  it("says that no lead is new, not that there are none", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ leads: [], page: 1, size: 25, total: 0 })),
    );
    renderPage();
    expect(await screen.findByText("No new leads")).toBeTruthy();
  });

  it("shows a load failure", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Leads are down" }, 500)),
    );
    renderPage();
    expect(await screen.findByText("Leads are down")).toBeTruthy();
  });
});
