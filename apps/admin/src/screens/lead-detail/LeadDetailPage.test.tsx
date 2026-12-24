import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { Link, MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { LeadDetailPage } from "./LeadDetailPage";
import { held } from "../../../test-page";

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

const lead = {
  id: "lead-1",
  site: "medmatepharmacy",
  type: "contact",
  status: "new",
  createdAt: "2026-11-14T08:00:00Z",
  name: "Ada",
  phone: "9845012345",
  email: "ada@example.com",
  pharmacyName: null,
  cityPincode: null,
  area: null,
  city: null,
  preferredTime: null,
  monthlySales: null,
  subject: "Order issue",
  message: "Need help",
  source: null,
  notes: null,
  plan: null,
  consent: true,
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
  return <div>{(useLocation().state as { notice: string }).notice}</div>;
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/leads/lead-1"]}>
        <Routes>
          <Route path="/leads/:leadId" element={<LeadDetailPage />} />
          <Route path="/leads" element={<Opened />} />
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

describe("LeadDetailPage", () => {
  // 04 rule 3
  it("opens the lead that waits longest after marking one, and the list after the last", async () => {
    let status = "new";
    let waiting = [{ ...lead, id: "lead-2" }];
    const patches: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : null;
        const url = requestUrl(input);
        const method = (init?.method ?? request?.method ?? "GET").toUpperCase();
        if (url.includes("/api/v1/leads/lead-1") && method === "PATCH") {
          const raw = init?.body ?? (request ? await request.clone().text() : "{}");
          const body = JSON.parse(String(raw || "{}")) as { status?: string };
          if (body.status === "new" || body.status === "contacted") status = body.status;
          patches.push(status);
          return json({ lead: { ...lead, status } });
        }
        if (url.includes("/api/v1/leads/lead-1")) return json({ lead: { ...lead, status } });
        if (url.includes("/api/v1/leads/lead-2")) {
          return json({ lead: { ...lead, id: "lead-2", name: "Bo", status: "contacted" } });
        }
        if (url.includes("status=new")) {
          return json({ leads: waiting, page: 1, size: 2, total: waiting.length });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    expect(await screen.findByRole("heading", { name: "Ada" })).toBeTruthy();
    expect(screen.getByText(/Contact form on MedMate Pharmacy, received /)).toBeTruthy();
    expect(screen.getByText("9845012345")).toBeTruthy();
    expect(screen.getByText("ada@example.com")).toBeTruthy();
    expect(screen.getByText("Order issue")).toBeTruthy();
    expect(screen.getByText("Need help")).toBeTruthy();
    expect(screen.getByText("Yes")).toBeTruthy();
    expect(screen.getByText("New")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Mark as contacted" }));
    expect(await screen.findByRole("heading", { name: "Bo" })).toBeTruthy();
    expect(screen.getByText("Ada is marked as contacted. This is the next one.")).toBeTruthy();
    expect(patches).toEqual(["contacted"]);

    cleanup();
    status = "new";
    waiting = [];
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mark as contacted" }));
    expect(await screen.findByText("Ada is marked as contacted.")).toBeTruthy();
    expect(screen.queryByRole("heading")).toBeNull();

    cleanup();
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mark as new" }));
    expect(await screen.findByText("The lead is marked as new.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Mark as contacted" })).toBeTruthy();
    expect(patches).toEqual(["contacted", "contacted", "new"]);
  });

  it("shows the load error when the lead cannot be opened", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not open this lead" }, 500)),
    );
    renderPage();
    expect(await screen.findByText("Could not open this lead")).toBeTruthy();
  });

  it("stays on the loading state until a lead id is present", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <LeadDetailPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading lead")).toBeTruthy();
  });

  it("shows the update error when marking the lead fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input instanceof Request ? input : null;
        const method = (request?.method ?? "GET").toUpperCase();
        if (method === "PATCH") return json({ detail: "Could not update this lead" }, 500);
        return json({ lead });
      }),
    );
    renderPage();
    expect(await screen.findByRole("heading", { name: "Ada" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Mark as contacted" }));
    expect(await screen.findByText("Could not update this lead")).toBeTruthy();
  });

  it("ignores a second click while the next lead opens", async () => {
    const queue = held();
    let status = "new";
    const patches: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        if (request.method === "PATCH") {
          status = ((await request.clone().json()) as { status: string }).status;
          patches.push(status);
        }
        if (request.url.includes("status=new")) {
          return queue.ask();
        }
        return json({ lead: { ...lead, status } });
      }),
    );
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Mark as contacted" }));
    const back = (await screen.findByRole("button", { name: "Mark as new" })) as HTMLButtonElement;
    expect(back.disabled).toBe(true);
    fireEvent.click(back);
    queue.send(json({ leads: [], page: 1, size: 2, total: 0 }));
    expect(await screen.findByText("Ada is marked as contacted.")).toBeTruthy();
    expect(patches).toEqual(["contacted"]);
  });

  it("does not carry the error of one lead to the next", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        if (request.method === "PATCH") return json({ detail: "Could not update this lead" }, 500);
        const id = request.url.split("/").pop()!;
        return json({ lead: { ...lead, id, name: id } });
      }),
    );
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/leads/lead-1"]}>
          <Link to="/leads/lead-2">Other lead</Link>
          <Routes>
            <Route path="/leads/:leadId" element={<LeadDetailPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Mark as contacted" }));
    expect(await screen.findByText("Could not update this lead")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Other lead" }));
    expect(await screen.findByRole("heading", { name: "lead-2" })).toBeTruthy();
    expect(screen.queryByText("Could not update this lead")).toBeNull();
  });
});
