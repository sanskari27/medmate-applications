import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { OffersPage } from "./OffersPage";
import { MemoryRouter } from "react-router-dom";
import { Header } from "@/components/organisms/Header/Header";
import { PageChromeProvider } from "@/components/organisms/PageChrome/PageChromeContext";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "staff",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: ["offers:read"],
    pinSetupRequired: false,
  },
};

const offers = {
  offers: [
    {
      id: "OFR-001",
      title: "Monsoon Health Sale",
      code: "NAMMA25",
      type: "pct",
      value: "10.00",
      scope: "all",
      target: null,
      active: true,
      itemCount: 2,
    },
    {
      id: "OFR-002",
      title: "Crocin offer",
      code: "CROCIN5",
      type: "flat",
      value: "5.00",
      scope: "product",
      target: "med-a",
      active: true,
      itemCount: 1,
    },
  ],
  products: [{ productId: "med-a", name: "Crocin Advance" }],
};

function json(body: unknown) {
  return new Response(JSON.stringify(body), {
    status: 200,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(body: unknown, permissions: string[]) {
  writeSession({ ...session, account: { ...session.account, permissions } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      if (url.includes("/export")) {
        return new Response("title\nNAMMA25\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      return json(body);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PageChromeProvider>
          <Header
            title="Export"
            sub=""
            rail
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
          <OffersPage />
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("OffersPage", () => {
  it("shows an empty list", async () => {
    renderPage({ offers: [], products: [] }, ["offers:read", "offers:create"]);
    expect(await screen.findByText("No offers yet")).toBeTruthy();
    expect(screen.getByText("Create a discount for products sold in this pharmacy.")).toBeTruthy();
  });

  it("shows a percent offer and a single-medicine offer", async () => {
    renderPage(offers, ["offers:read", "offers:create", "offers:update", "offers:delete"]);
    expect(await screen.findByText("NAMMA25")).toBeTruthy();
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:offers");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    fireEvent.change(screen.getByLabelText("Search offers"), { target: { value: "NAMMA" } });
    fireEvent.change(screen.getByLabelText("Offer status"), { target: { value: "active" } });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalledTimes(2));
    fireEvent.change(screen.getByLabelText("Search offers"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Offer status"), { target: { value: "all" } });
    expect(screen.getByText("10.00% OFF")).toBeTruthy();
    expect(screen.getByText("all products")).toBeTruthy();
    expect(screen.getByText("1 product")).toBeTruthy();
  });

  it("searches inventory when the offer targets one product", async () => {
    const urls: string[] = [];
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["offers:read", "offers:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        urls.push(String(input instanceof Request ? input.url : input));
        return json({ offers: [], products: [] });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <OffersPage />
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Create offer" }));
    fireEvent.change(screen.getByLabelText("Applies to"), { target: { value: "product" } });
    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "crocin" } });
    await waitFor(() => {
      expect(
        urls.some(
          (url) =>
            url.includes("/pharmacy/inventory") &&
            url.includes("size=25") &&
            url.includes("q=crocin"),
        ),
      ).toBe(true);
    });
  });

  it("lists a pharmacy coupon in Online offers", async () => {
    writeSession({
      ...session,
      account: {
        ...session.account,
        permissions: ["offers:read", "offers:create", "offers:update"],
      },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input instanceof Request ? input.url : input);
        if (url.includes("/pharmacy/coupons")) {
          return json({
            coupons: [
              {
                id: "coupon-1",
                code: "STORE10",
                title: "Store welcome",
                discountType: "pct",
                discountValue: "10.00",
                maxDiscount: null,
                minOrder: null,
                startsAt: null,
                endsAt: null,
                maxRedemptions: null,
                maxPerCustomer: 1,
                active: true,
                redemptions: 0,
                banner: { contentType: "image/png", url: "https://files.example/banner.png" },
              },
            ],
          });
        }
        return json({ offers: [], products: [] });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <OffersPage />
      </Provider>,
    );
    expect(await screen.findByRole("heading", { name: "Online offers" })).toBeTruthy();
    expect(await screen.findByText("STORE10")).toBeTruthy();
    expect(screen.getByText("10% OFF")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Create coupon" }));
    expect(screen.getByRole("dialog", { name: "Create coupon" })).toBeTruthy();
    expect(screen.getByLabelText("Coupon code")).toBeTruthy();
  });

  it("hides create, pause, edit, and delete without those keys", async () => {
    renderPage(offers, ["offers:read"]);
    expect(await screen.findByText("NAMMA25")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Create offer" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Create coupon" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Toggle offer" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Edit" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Delete" })).toBeNull();
  });

  it("filters, edits, toggles, and deletes an offer", async () => {
    const catalog = {
      offers: [
        offers.offers[0],
        {
          ...offers.offers[1],
          id: "OFR-3",
          title: "Paused sale",
          code: "PAUSE",
          active: false,
          itemCount: 3,
        },
      ],
      products: offers.products,
    };
    const mode = { createFail: true, updateFail: true, deleteFail: true };
    writeSession({
      ...session,
      account: {
        ...session.account,
        permissions: ["offers:read", "offers:create", "offers:update", "offers:delete"],
      },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = init?.method ?? "GET";
        const fail = (detail: string) =>
          new Response(JSON.stringify({ detail }), {
            status: 400,
            headers: { "content-type": "application/json" },
          });
        const ok = (body: unknown) =>
          new Response(JSON.stringify(body), {
            status: 200,
            headers: { "content-type": "application/json" },
          });
        if (url.includes("/coupons")) return ok({ coupons: [] });
        if (url.includes("/inventory")) return ok({ products: [] });
        if (method === "POST" && url.includes("/offers")) {
          return mode.createFail ? fail("save nope") : ok({ offer: catalog.offers[0] });
        }
        if (method === "PATCH")
          return mode.updateFail ? fail("update nope") : ok({ offer: catalog.offers[0] });
        if (method === "DELETE") return mode.deleteFail ? fail("delete nope") : ok({});
        return ok(catalog);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <OffersPage />
      </Provider>,
    );
    expect(await screen.findByText("PAUSE")).toBeTruthy();
    expect(screen.getAllByText("Paused").length).toBeGreaterThan(0);
    expect(screen.getByText(/3 items/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search offers"), { target: { value: "zzz" } });
    expect(screen.getByText("No offers match this filter.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Offer status"), { target: { value: "paused" } });
    fireEvent.change(screen.getByLabelText("Search offers"), { target: { value: "pause" } });
    expect(screen.getByText("Paused sale")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Offer status"), { target: { value: "active" } });
    fireEvent.change(screen.getByLabelText("Search offers"), { target: { value: "" } });
    fireEvent.click(screen.getByRole("switch", { name: "Toggle Monsoon Health Sale" }));
    await waitFor(() =>
      expect(
        vi.mocked(fetch).mock.calls.some((call) => {
          const init = call[1] as RequestInit | undefined;
          return init?.method === "PATCH";
        }),
      ).toBe(true),
    );
    mode.updateFail = false;

    fireEvent.click(screen.getAllByRole("button", { name: "Edit" })[0]);
    fireEvent.change(screen.getByPlaceholderText("Monsoon Health Sale"), {
      target: { value: "Edited sale" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Save offer" }));
    await waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit offer" })).toBeNull());

    fireEvent.click(screen.getByRole("button", { name: "Create offer" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog", { name: "Create offer" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Create offer" }));
    fireEvent.change(screen.getByPlaceholderText("NAMMA25"), { target: { value: "NEW10" } });
    fireEvent.change(screen.getByPlaceholderText("Monsoon Health Sale"), {
      target: { value: "New sale" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Launch offer" }));
    expect(await screen.findByText("save nope")).toBeTruthy();
    mode.createFail = false;
    fireEvent.click(screen.getByRole("button", { name: "Launch offer" }));
    await waitFor(() => expect(screen.queryByRole("dialog", { name: "Create offer" })).toBeNull());

    fireEvent.click(screen.getAllByRole("button", { name: "Delete" })[0]);
    const dialog = screen.getByRole("dialog", { name: "Delete this offer?" });
    fireEvent.click(dialog);
    expect(screen.getByRole("dialog", { name: "Delete this offer?" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog", { name: "Delete this offer?" })).toBeNull();
    fireEvent.click(screen.getAllByRole("button", { name: "Delete" })[0]);
    fireEvent.click(screen.getAllByRole("button", { name: "Delete" }).at(-1) as HTMLElement);
    expect(await screen.findByText("delete nope")).toBeTruthy();
    mode.deleteFail = false;
    fireEvent.click(screen.getAllByRole("button", { name: "Delete" }).at(-1) as HTMLElement);
    await waitFor(() =>
      expect(screen.queryByRole("dialog", { name: "Delete this offer?" })).toBeNull(),
    );
    fireEvent.click(screen.getAllByRole("button", { name: "Delete" })[0]);
    fireEvent.click(
      screen.getByRole("dialog", { name: "Delete this offer?" }).parentElement as HTMLElement,
    );
    expect(screen.queryByRole("dialog", { name: "Delete this offer?" })).toBeNull();
  });

  it("shows loading and a load error", async () => {
    writeSession(session);
    let release: (response: Response) => void = () => undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = resolve;
          }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <OffersPage />
      </Provider>,
    );
    expect(screen.getByText("Loading offers")).toBeTruthy();
    release(
      new Response(JSON.stringify({ detail: "down" }), {
        status: 500,
        headers: { "content-type": "application/json" },
      }),
    );
    expect(await screen.findByText("down")).toBeTruthy();
  });
});
