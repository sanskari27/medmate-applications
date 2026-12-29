import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Account, Session } from "@/libs/types";
import { rightsOf } from "../../test-rights";
import { AppRouter } from "./AppRouter";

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
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    rights: rightsOf("admin"),
    pinSetupRequired: false,
  },
};

function renderAt(path: string) {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <AppRouter />
      </MemoryRouter>
    </Provider>,
  );
}

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function account(overrides: Partial<Account> = {}): Account {
  const roles = overrides.accountType === "staff" ? (overrides.subtypes ?? []) : ["admin"];
  return { ...session.account, rights: rightsOf(...roles), ...overrides };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

async function logIn() {
  fireEvent.click(screen.getByRole("button", { name: "Get started" }));
  fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
    target: { value: "9876543210" },
  });
  fireEvent.click(screen.getByRole("button", { name: "Continue" }));
  fireEvent.change(await screen.findByPlaceholderText("••••••"), {
    target: { value: "654321" },
  });
  fireEvent.click(screen.getByRole("button", { name: "Verify & log in" }));
}

const link = (name: string) => screen.queryByRole("link", { name: new RegExp(`^${name}`) });

/** The menu as the person sees it: the groups with the names of their links. */
function menu() {
  const nav = screen.getByRole("navigation", { name: "Main" });
  return within(nav)
    .getAllByRole("group")
    .map((group) => [
      group.firstElementChild!.textContent,
      ...within(group)
        .getAllByRole("link")
        .map((item) => item.firstChild!.textContent),
    ]);
}

function signIn(role: string) {
  const staff = { ...session, account: account({ accountType: "staff", subtypes: [role] }) };
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session: staff, pinReset: false }));
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("AppRouter", () => {
  it("sends a login code and asks for the OTP", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    expect(screen.queryByRole("button", { name: "I already have an account · Log in" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    expect(screen.queryByRole("radiogroup", { name: "Account" })).toBeNull();
    expect(screen.queryByText(/Business name/)).toBeNull();
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));

    expect(await screen.findByPlaceholderText("••••••")).toBeTruthy();
    expect(screen.queryByText("Demo OTP:")).toBeNull();
  });

  it("stays on the OTP step when the code is rejected", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
        if (url.includes("/auth/otp/verify")) {
          const body = typeof input === "string" ? "" : await input.text();
          expect(body).toContain("000000");
          return json({ title: "Unauthorized", detail: "Code was not accepted" }, 401);
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    expect(await screen.findByRole("button", { name: "Verify & log in" })).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("••••••"), { target: { value: "000000" } });
    fireEvent.click(screen.getByRole("button", { name: "Verify & log in" }));
    expect(await screen.findByText("Code was not accepted")).toBeTruthy();
  });

  it("shows the PIN step when the API asks for a PIN", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) return json({ mode: "pin" });
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    expect(await screen.findByText("4-digit PIN")).toBeTruthy();
  });

  // 01 ACC-14
  it("opens the own account to a role without any other platform right", async () => {
    signIn("finance");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ email: null, waiting: null })),
    );
    renderAt("/account");
    expect(await screen.findByRole("heading", { name: "Your account" })).toBeTruthy();
  });

  it("redirects a signed-out visit to the login screen", () => {
    renderAt("/dashboard");
    expect(screen.getByRole("button", { name: "Get started" })).toBeTruthy();
  });

  it("opens an empty page after a verified login", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
        if (url.includes("/auth/otp/verify")) {
          const body = typeof input === "string" ? "" : await input.text();
          expect(JSON.parse(body).accountType).toBe("platform");
          return json(session);
        }
        if (url.includes("/auth/sign-out")) return new Response(null, { status: 204 });
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    await logIn();
    expect(await screen.findByRole("navigation", { name: "Main" })).toBeTruthy();
    // 04, "The menu"
    expect(menu()).toEqual([
      ["Today", "Home", "Team Chat", "Approvals", "My requests"],
      ["Orders", "All orders", "Stuck orders"],
      ["Pharmacies", "Directory", "Applications"],
      ["Riders", "Directory", "Applications", "Bank changes"],
      ["Clinical", "Uploads", "Order prescriptions", "Medicine requests"],
      ["Money", "Payouts", "Pharmacy payments", "Rider cash", "Cash-outs"],
      ["Growth and support", "Cases", "FAQs", "Leads", "Coupons"],
      [
        "Platform",
        "Catalogue",
        "App sections",
        "Opening stock",
        "Staff",
        "Audit log",
        "Sensitive views",
        "Send log",
        "Channel health",
        "Role guide",
      ],
    ]);
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.getByText("Platform admin")).toBeTruthy();
    expect(screen.getByText("Namma")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(await screen.findByRole("button", { name: "Get started" })).toBeTruthy();
  });

  it("signs compliance staff in and shows the applications", async () => {
    const compliance: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["compliance"], displayName: "Nia" }),
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) {
          const body = typeof input === "string" ? "" : await input.text();
          expect(JSON.parse(body).accountType).toBe("platform");
          return json({ mode: "otp" });
        }
        if (url.includes("/auth/otp/verify")) {
          const body = typeof input === "string" ? "" : await input.text();
          expect(JSON.parse(body).accountType).toBe("platform");
          return json(compliance);
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    await logIn();
    await screen.findByRole("navigation", { name: "Main" });
    expect(menu()).toContainEqual(["Pharmacies", "Directory", "Applications"]);
    expect(menu()).toContainEqual(["Riders", "Directory", "Applications"]);
    expect(link("Leads")).toBeNull();
    expect(screen.getByText("Compliance")).toBeTruthy();
  });

  it("shows the role when the account has no name", async () => {
    const nameless: Session = {
      ...session,
      account: account({ displayName: null }),
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
        if (url.includes("/auth/otp/verify")) return json(nameless);
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    await logIn();
    expect(await screen.findByText("Platform admin")).toBeTruthy();
    expect(screen.queryByText("Pharmacist")).toBeNull();
    expect(screen.getByText("Namma")).toBeTruthy();
  });

  it("signs finance in and hides the applications", async () => {
    const finance: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["finance"], displayName: "Faye" }),
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
        if (url.includes("/auth/otp/verify")) return json(finance);
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    await logIn();
    await screen.findByRole("navigation", { name: "Main" });
    // 01 AC-1, and 04: a group without a page for the role is hidden.
    expect(menu()).toEqual([
      ["Today", "Home", "Team Chat", "My requests"],
      ["Orders", "All orders", "Stuck orders"],
      ["Pharmacies", "Directory"],
      ["Riders", "Directory", "Bank changes"],
      ["Money", "Payouts", "Pharmacy payments", "Rider cash", "Cash-outs"],
      ["Growth and support", "Coupons"],
      ["Platform", "Role guide"],
    ]);
    expect(screen.getByText("Finance")).toBeTruthy();
  });

  it("keeps the applications when finance staff also hold compliance", async () => {
    const both: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["finance", "compliance"] }),
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
        if (url.includes("/auth/otp/verify")) return json(both);
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/");
    await logIn();
    await screen.findByRole("navigation", { name: "Main" });
    expect(menu()).toContainEqual(["Pharmacies", "Directory", "Applications"]);
    expect(screen.getByText("Compliance, Finance")).toBeTruthy();
  });

  // 01 AC-1 and AC-2, and 04: every menu item opens its page.
  it.each([
    ["finance", "/rider-cash", "Rider cash"],
    ["finance", "/cash-outs", "Cash-outs"],
    ["finance", "/payouts", "Payouts"],
    ["finance", "/coupons", "Coupons"],
    ["sales", "/leads", "Leads"],
    ["sales", "/catalog", "Catalogue"],
    ["sales", "/inventory-prep", "Opening stock"],
    ["sales", "/app-sections", "App sections"],
    ["support", "/support", "Cases"],
    ["support", "/support/faqs", "FAQs"],
    ["support", "/orders?status=STUCK&sort=oldest", "Stuck orders"],
    ["compliance", "/riders?status=pending", "Applications"],
    ["compliance", "/users", "Staff"],
    ["compliance", "/audit", "Audit log"],
    ["pharmacist", "/prescriptions", "Uploads"],
    ["pharmacist", "/order-prescriptions", "Order prescriptions"],
    ["pharmacist", "/medicine-requests", "Medicine requests"],
    ["finance", "/team-chat", "Team Chat"],
  ])("opens for %s the page %s from the menu", async (role, path, label) => {
    vi.stubGlobal(
      "WebSocket",
      class {
        close() {}
      },
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "The server is down" }, 500)),
    );
    signIn(role);
    renderAt("/role-guide");
    const item = screen
      .getAllByRole("link", { name: new RegExp(`^${label}`) })
      .find((element) => element.getAttribute("href") === path)!;
    fireEvent.click(item);
    expect(item.getAttribute("aria-current")).toBe("page");
    expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
    expect(screen.queryByText("Your role cannot open this page")).toBeNull();
  });

  // 01 AC-8. The prescription row is 04 AC-9.
  it.each([
    ["/reviews", "finance", "Applications", "Compliance or Admin", "applications:act"],
    ["/reviews/shop-1", "finance", "Applications", "Compliance or Admin", "applications:act"],
    ["/support", "finance", "Cases", "Support, Compliance or Admin", "support:read"],
    ["/users", "finance", "Staff", "Compliance or Admin", "staff:read"],
    ["/audit", "support", "Audit log", "Compliance or Admin", "audit:read"],
    ["/leads", "finance", "Leads", "Support, Sales or Admin", "leads:act"],
    ["/payouts", "support", "Payouts", "Finance, Compliance or Admin", "payouts:read"],
    ["/inventory-prep", "support", "Opening stock", "Sales or Admin", "catalog:act"],
    ["/prescriptions/rx-1", "finance", "Uploads", "Pharmacist or Admin", "prescriptions:act"],
    ["/orders", "sales", "All orders", "Finance or Support", "orders:read"],
  ])("at %s tells %s who can open it", async (path, role, label, holders, right) => {
    const roles = ["Finance", "Support", "Sales", "Compliance", "Pharmacist", "Admin"].map(
      (name) => ({ key: name.toLowerCase(), label: name }),
    );
    const guide = {
      roles,
      rights: [
        {
          key: right,
          area: label,
          roles: roles.filter((item) => holders.includes(item.label)).map((item) => item.key),
        },
      ],
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(guide)),
    );
    signIn(role);
    renderAt(path);
    expect(await screen.findByText(new RegExp(`This page is for ${holders}\\.`))).toBeTruthy();
    expect(link(label)).toBeNull();
    expect(
      screen.getByRole("heading", { level: 1, name: "Your role cannot open this page" }),
    ).toBeTruthy();
  });

  it("clears a stored pharmacy session", async () => {
    const pharmacy: Session = {
      ...session,
      account: account({ accountType: "pharmacy", subtypes: [] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: pharmacy, pinReset: false }),
    );
    const fetchMock = vi.fn(async (input: RequestInfo) => {
      const url = requestUrl(input);
      if (url.includes("/auth/sign-out")) return new Response(null, { status: 204 });
      return json({ detail: "Not found" }, 404);
    });
    vi.stubGlobal("fetch", fetchMock);

    renderAt("/dashboard");
    expect(await screen.findByRole("button", { name: "Get started" })).toBeTruthy();
    await waitFor(() => {
      expect(
        fetchMock.mock.calls.some((call) =>
          requestUrl(call[0] as RequestInfo).includes("/auth/sign-out"),
        ),
      ).toBe(true);
    });
  });
});
