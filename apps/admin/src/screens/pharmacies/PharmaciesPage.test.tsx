import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { PharmaciesPage } from "./PharmaciesPage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "staff",
    phone: "+919876543210",
    displayName: "Faye",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: ["finance"],
    permissions: [],
    pinSetupRequired: false,
  },
};

const named = {
  pharmacyId: "named",
  name: "Care Pharmacy",
  phone: "+919111111111",
  status: "approved",
  blockState: "clear",
  city: "Pune",
  createdAt: "2026-11-01T10:00:00Z",
};

const blank = {
  pharmacyId: "blank",
  name: null,
  phone: "+919222222222",
  status: "incomplete",
  blockState: "blocked",
  city: null,
  createdAt: "2026-11-02T10:00:00Z",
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
  const navigate = useNavigate();
  return <button onClick={() => navigate(-1)}>Browser back</button>;
}

function Address() {
  return <output data-testid="address">{useLocation().search}</output>;
}

function renderPage(entry = "/pharmacies") {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[entry]}>
        <Address />
        <Routes>
          <Route path="/pharmacies" element={<PharmaciesPage />} />
          <Route path="/pharmacies/:pharmacyId" element={<Opened />} />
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

function stubOwners(body: unknown, status = 200) {
  const urls: string[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo) => {
      const url = requestUrl(input);
      if (!url.includes("/pharmacy-owners")) return json({ detail: "Not found" }, 404);
      urls.push(url);
      return json(body, status);
    }),
  );
  return urls;
}

const listed = (owners: unknown[]) => ({ owners, page: 1, size: 25, total: owners.length });

describe("PharmaciesPage", () => {
  it("shows the owner name, phone, status, block state, city and date", async () => {
    stubOwners(listed([named, blank]));
    renderPage();
    const link = await screen.findByRole("link", { name: "Care Pharmacy" });
    expect(link.getAttribute("href")).toBe("/pharmacies/named");
    const table = within(screen.getByRole("table"));
    for (const text of ["+919111111111", "Approved", "Active", "Pune", "Incomplete", "Blocked"]) {
      expect(table.getByText(text)).toBeTruthy();
    }
    expect(screen.getByRole("link", { name: "+919222222222" })).toBeTruthy();
    expect(table.getByText("—")).toBeTruthy();
    expect(document.querySelector("time")?.getAttribute("dateTime")).toBe(named.createdAt);
    expect(screen.getByText("2 pharmacies")).toBeTruthy();
  });

  // 04 AC-5
  it("keeps the filters in the address and the request, and shows them again after Back", async () => {
    const urls = stubOwners(listed([named]));
    renderPage();
    await screen.findByRole("link", { name: "Care Pharmacy" });
    expect(urls[0]).toContain("/pharmacy-owners?page=1&size=25&sort=name");
    expect(urls[0]).not.toMatch(/[?&](q|status|block)=/);

    fireEvent.change(screen.getByRole("searchbox", { name: "Search pharmacies" }), {
      target: { value: "care" },
    });
    fireEvent.submit(screen.getByRole("searchbox").closest("form")!);
    fireEvent.change(screen.getByRole("combobox", { name: "Status" }), {
      target: { value: "approved" },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Block state" }), {
      target: { value: "clear" },
    });
    fireEvent.change(screen.getByRole("combobox", { name: "Sort pharmacies" }), {
      target: { value: "newest" },
    });
    const address = screen.getByTestId("address").textContent!;
    for (const part of ["q=care", "status=approved", "block=clear", "sort=newest"]) {
      expect(address).toContain(part);
      await vi.waitFor(() => expect(urls.at(-1)).toContain(part));
    }

    fireEvent.click(await screen.findByRole("link", { name: "Care Pharmacy" }));
    fireEvent.click(screen.getByRole("button", { name: "Browser back" }));
    expect((await screen.findByRole("searchbox")).getAttribute("value")).toBe("care");
    const value = (name: string) =>
      (screen.getByRole("combobox", { name }) as HTMLSelectElement).value;
    expect(value("Status")).toBe("approved");
    expect(value("Block state")).toBe("clear");
    expect(value("Sort pharmacies")).toBe("newest");

    // The sort is not a filter.
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    expect(screen.getByTestId("address").textContent).toBe("?sort=newest");
    expect(screen.queryByRole("button", { name: "Clear filters" })).toBeNull();
  });

  it("says when there are no owners", async () => {
    stubOwners(listed([]));
    renderPage();
    expect(await screen.findByText("No pharmacy owners yet.")).toBeTruthy();
  });

  it("shows a problem detail and no rows when the list fails", async () => {
    stubOwners({ detail: "Pharmacy owners are not available" }, 403);
    renderPage();
    expect(await screen.findByText("Pharmacy owners are not available")).toBeTruthy();
    expect(screen.queryByRole("link")).toBeNull();
  });
});
