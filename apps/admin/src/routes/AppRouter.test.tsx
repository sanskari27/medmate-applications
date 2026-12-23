import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Account, Session } from "@/libs/types";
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
  return { ...session.account, ...overrides };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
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
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(await screen.findByPlaceholderText("••••••"), {
      target: { value: "654321" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Verify & log in" }));
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    const nav = document.querySelector("[data-slot=nav]");
    expect(nav).toBeTruthy();
    const names = within(nav as HTMLElement)
      .getAllByRole("button")
      .map((button) => button.textContent?.trim());
    expect(names).toEqual([
      "Home",
      "Pharmacies",
      "Reviews",
      "Riders",
      "Rider cash",
      "Prescriptions",
      "Order Prescriptions",
      "Medicine requests",
      "Orders",
      "Payouts",
      "Support",
      "Leads",
      "Manage Catalog",
      "Prepare Inventory",
      "App sections",
      "Coupons",
      "Manage Staffs",
    ]);
    const sections = [
      ...(nav as HTMLElement).querySelectorAll("[data-slot=nav-section-label]"),
    ].map((label) => label.textContent);
    expect(sections).toEqual([
      "Pharmacies",
      "Riders",
      "Prescriptions",
      "Operations",
      "Support",
      "Leads",
      "Catalog",
      "Coupons",
      "Staff management",
    ]);
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.getByText("Platform admin")).toBeTruthy();
    expect(screen.getByText("Namma")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(await screen.findByRole("button", { name: "Get started" })).toBeTruthy();
  });

  it("signs compliance staff in and shows Reviews", async () => {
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
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(await screen.findByPlaceholderText("••••••"), {
      target: { value: "654321" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Verify & log in" }));
    expect(await screen.findByRole("button", { name: "Reviews" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Riders" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Pharmacies" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Orders" })).toBeNull();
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
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(await screen.findByPlaceholderText("••••••"), {
      target: { value: "654321" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Verify & log in" }));
    expect(await screen.findByText("Platform admin")).toBeTruthy();
    expect(screen.queryByText("Pharmacist")).toBeNull();
    expect(screen.getByText("Namma")).toBeTruthy();
  });

  it("signs finance in and hides Reviews", async () => {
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
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(await screen.findByPlaceholderText("••••••"), {
      target: { value: "654321" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Verify & log in" }));
    expect(await screen.findByRole("button", { name: "Pharmacies" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Reviews" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Support" })).toBeNull();
    const nav = document.querySelector("[data-slot=nav]");
    const names = within(nav as HTMLElement)
      .getAllByRole("button")
      .map((button) => button.textContent?.trim());
    expect(names).toEqual(["Home", "Pharmacies"]);
    const sections = [
      ...(nav as HTMLElement).querySelectorAll("[data-slot=nav-section-label]"),
    ].map((label) => label.textContent);
    expect(sections).toEqual(["Pharmacies"]);
    expect(screen.getByText("Finance")).toBeTruthy();
  });

  it("keeps Reviews when finance staff also hold compliance", async () => {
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
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9876543210" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(await screen.findByPlaceholderText("••••••"), {
      target: { value: "654321" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Verify & log in" }));
    expect(await screen.findByRole("button", { name: "Reviews" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Pharmacies" })).toBeTruthy();
    expect(screen.getByText("Compliance, Finance")).toBeTruthy();
  });

  it("sends a finance session from Reviews back to Home", async () => {
    const finance: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["finance"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: finance, pinReset: false, portalChoice: "finance" }),
    );
    renderAt("/reviews");
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Reviews" })).toBeNull();
    expect(screen.getByRole("button", { name: "Pharmacies" })).toBeTruthy();
  });

  it("sends finance staff away from Support", async () => {
    const finance: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["finance"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: finance, pinReset: false, portalChoice: "finance" }),
    );
    renderAt("/support");
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Support" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Leads" })).toBeNull();
  });

  it("sends staff away from Users", async () => {
    const finance: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["finance"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: finance, pinReset: false, portalChoice: "finance" }),
    );
    renderAt("/users");
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Manage Staffs" })).toBeNull();
  });

  it("opens Rider cash and Payouts for compliance and sends finance and support away", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/rider-cashouts")) return json({ cashouts: [] });
        if (url.includes("/rider-cash")) return json({ riders: [] });
        if (url.includes("/payouts")) {
          return json({ payouts: [], due: "0.00", page: 1, size: 25, total: 0 });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    const open = (path: string, subtype: string) => {
      const staff = { ...session, account: account({ accountType: "staff", subtypes: [subtype] }) };
      sessionStorage.setItem(
        SESSION_STORAGE_KEY,
        JSON.stringify({ session: staff, pinReset: false }),
      );
      renderAt(path);
    };
    open("/rider-cash", "compliance");
    expect(await screen.findByText("No rider holds cash.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Payouts" })).toBeTruthy();
    cleanup();
    open("/payouts", "compliance");
    expect(await screen.findByText("No payouts match.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Rider cash" })).toBeTruthy();
    cleanup();
    for (const [path, subtype] of [
      ["/rider-cash", "support"],
      ["/payouts", "finance"],
    ] as const) {
      open(path, subtype);
      expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
      expect(screen.queryByRole("button", { name: "Rider cash" })).toBeNull();
      expect(screen.queryByRole("button", { name: "Payouts" })).toBeNull();
      cleanup();
    }
  });

  it("opens Users for an admin", async () => {
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json([])),
    );
    renderAt("/users");
    expect(await screen.findByRole("button", { name: "Add user" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Manage Staffs" })).toBeTruthy();
    expect(screen.getByText("Staff management")).toBeTruthy();
    expect(await screen.findByText("No staff yet.")).toBeTruthy();
  });

  it("sends finance staff away from Leads", async () => {
    const finance: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["finance"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: finance, pinReset: false, portalChoice: "finance" }),
    );
    renderAt("/leads");
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Leads" })).toBeNull();
  });

  it("shows Manage Catalog to sales and sends support away", async () => {
    const sales: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["sales"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: sales, pinReset: false }),
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/catalog")) {
          return json({
            drug: { items: [], page: 1, size: 25, total: 0 },
            fmcg: { items: [], page: 1, size: 25, total: 0 },
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderAt("/catalog");
    expect(await screen.findByRole("button", { name: "Manage Catalog" })).toBeTruthy();
    expect(await screen.findByText("No drugs match.")).toBeTruthy();
    cleanup();
    sessionStorage.clear();

    const support: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["support"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: support, pinReset: false }),
    );
    renderAt("/catalog");
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Manage Catalog" })).toBeNull();
  });

  it("shows Coupons to sales and sends finance away", async () => {
    const sales: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["sales"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: sales, pinReset: false }),
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/coupons") || url.includes("/pharmacy-owners")) {
          return json({ coupons: [], owners: [], page: 1, size: 25, total: 0 });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderAt("/coupons");
    expect(await screen.findByRole("button", { name: "Coupons" })).toBeTruthy();
    expect(await screen.findByText("No coupons yet.")).toBeTruthy();
    cleanup();
    sessionStorage.clear();

    const finance: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["finance"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: finance, pinReset: false }),
    );
    renderAt("/coupons");
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Coupons" })).toBeNull();
  });

  it("shows Prepare Inventory to sales and sends support away", async () => {
    const sales: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["sales"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: sales, pinReset: false }),
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/inventory-prep")) return json({ lists: [] });
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderAt("/inventory-prep");
    expect(await screen.findByRole("button", { name: "Prepare Inventory" })).toBeTruthy();
    expect(await screen.findByText("No lists yet.")).toBeTruthy();
    cleanup();
    sessionStorage.clear();

    const support: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["support"] }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: support, pinReset: false }),
    );
    renderAt("/inventory-prep");
    expect(await screen.findByText("Pharmacy fleet")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Prepare Inventory" })).toBeNull();
  });

  it("shows Support to support staff", async () => {
    const support: Session = {
      ...session,
      account: account({ accountType: "staff", subtypes: ["support"], displayName: "Nia" }),
    };
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({ session: support, pinReset: false, portalChoice: "support" }),
    );
    vi.stubGlobal(
      "WebSocket",
      class {
        onclose: (() => void) | null = null;
        constructor() {}
        send() {}
        close() {
          this.onclose?.();
        }
      },
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json([])),
    );
    renderAt("/support");
    expect(await screen.findByRole("heading", { name: "FAQs" })).toBeTruthy();
    const nav = document.querySelector("[data-slot=nav]");
    const names = within(nav as HTMLElement)
      .getAllByRole("button")
      .map((button) => button.textContent?.trim());
    expect(names).toEqual(["Home", "Pharmacies", "Orders", "Support", "Leads"]);
    expect(screen.queryByRole("button", { name: "Reviews" })).toBeNull();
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
