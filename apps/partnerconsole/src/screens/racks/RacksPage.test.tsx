import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { RacksPage } from "./RacksPage";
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
    permissions: ["racks:read"],
    pinSetupRequired: false,
  },
};

const racks = {
  racks: ["A1", "B2"],
  products: [
    {
      productId: "DR100",
      name: "Crocin Advance",
      marketer: "GSK",
      composition: "Paracetamol",
      form: "Tablet",
      pack: "Strip",
      type: "Tablet",
      reorderLevel: 20,
      rack: "A1",
      rackAlt: null,
      batches: [{ batchNo: "B1", expiry: "2027-03", qty: 5, rate: "10.00", mrp: "18.00" }],
    },
    {
      productId: "DR80",
      name: "Bulk Drops",
      marketer: "Cipla",
      composition: "Sodium chloride",
      form: "Drops",
      pack: "Bottle",
      type: "Drops",
      reorderLevel: 10,
      rack: null,
      rackAlt: null,
      batches: [{ batchNo: "B2", expiry: "2027-06", qty: 2, rate: "10.00", mrp: "15.00" }],
    },
  ],
};

function renderPage(permissions: string[] = ["racks:read"]) {
  writeSession({ ...session, account: { ...session.account, permissions } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      if (url.includes("/export")) {
        return new Response("Rack,Medicine\nA1,Crocin Advance\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      const body = url.includes("/pharmacy/inventory")
        ? { total: racks.products.length, products: racks.products }
        : {
            ...racks,
            products: [
              ...racks.products,
              { id: "ghost", name: "Shelf only", rack: "A1" },
              { name: "Nameless", rack: null },
            ],
          };
      return new Response(JSON.stringify(body), {
        status: 200,
        headers: { "content-type": "application/json" },
      });
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PageChromeProvider>
          <Header
            title="Racks"
            sub=""
            rail
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
          <RacksPage />
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
}

describe("RacksPage", () => {
  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.unstubAllGlobals();
  });

  it("shows the map, the empty rack, and hides create and export without those keys", async () => {
    renderPage();
    expect(await screen.findByText("Racks created")).toBeTruthy();
    expect(screen.getByText("Racks / zones")).toBeTruthy();
    expect(screen.getByText("Medicines mapped")).toBeTruthy();
    expect(screen.getByText("No location yet")).toBeTruthy();
    expect(screen.getByRole("button", { name: /Rack map/ })).toBeTruthy();
    expect(screen.getByRole("button", { name: /Assign locations/ })).toBeTruthy();
    expect(screen.getByText("B2")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Add rack/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "Export CSV" })).toBeNull();
    expect(screen.getByRole("button", { name: /Print rack labels/ })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Crocin Advance/ }));
    expect(screen.getByRole("dialog", { name: "Crocin Advance" })).toBeTruthy();
  });

  it("opens assign locations for medicines with no rack", async () => {
    renderPage(["racks:read", "racks:update"]);
    fireEvent.click(await screen.findByRole("button", { name: /Assign locations/ }));
    expect(screen.getByLabelText("Rack")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Bulk Drops/ })).toBeNull();
    expect(screen.getByText("Bulk Drops")).toBeTruthy();
    expect(screen.queryByText("Crocin Advance")).toBeNull();
  });

  it("shows loading and a load error", async () => {
    writeSession(session);
    const pending: ((response: Response) => void)[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            pending.push(resolve);
          }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Racks"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <RacksPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading racks")).toBeTruthy();
    for (const release of pending) {
      release(new Response(JSON.stringify({ detail: "down" }), { status: 500 }));
    }
    expect(await screen.findByText("down")).toBeTruthy();
  });

  it("exports, creates, prints, assigns, and edits a rack", async () => {
    writeSession({
      ...session,
      account: {
        ...session.account,
        permissions: ["racks:read", "racks:create", "racks:update", "racks:export"],
      },
    });
    let failPlace = true;
    let failCreate = true;
    let failBulk = true;
    URL.createObjectURL = vi.fn(() => "blob:audit");
    URL.revokeObjectURL = vi.fn();
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, "click")
      .mockImplementation(() => undefined);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = init?.method ?? "GET";
        const body = (detail: string, status = 400) =>
          new Response(JSON.stringify({ detail }), {
            status,
            headers: { "content-type": "application/json" },
          });
        const ok = (value: unknown) =>
          new Response(JSON.stringify(value), {
            status: 200,
            headers: { "content-type": "application/json" },
          });
        if (url.includes("/location/bulk") && method === "POST") {
          return failBulk ? body("bulk nope") : ok({ ok: true });
        }
        if (url.includes("/location") && method === "PATCH") {
          return failPlace ? body("place nope") : ok({ product: {} });
        }
        if (url.includes("/pharmacy/racks") && method === "POST") {
          return failCreate ? body("rack nope") : ok(racks);
        }
        if (url.includes("/export")) {
          return new Response("Rack,Medicine\nA1,Crocin Advance\n", {
            status: 200,
            headers: { "content-type": "text/csv" },
          });
        }
        return ok(racks);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Racks"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <RacksPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText(/1 medicine have no rack location yet/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Assign now" }));
    fireEvent.click(screen.getByRole("button", { name: /Rack map/ }));
    fireEvent.change(screen.getByLabelText("Search racks"), { target: { value: "crocin" } });
    fireEvent.change(screen.getByLabelText("Search racks"), { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(click).toHaveBeenCalled());
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:audit");

    const code = screen.getByLabelText("Rack code");
    fireEvent.keyDown(code, { key: "Enter" });
    fireEvent.change(code, { target: { value: "c1" } });
    fireEvent.click(screen.getByRole("button", { name: "Add rack" }));
    expect(await screen.findByText("rack nope")).toBeTruthy();
    failCreate = false;
    fireEvent.click(screen.getByRole("button", { name: "Add rack" }));
    await waitFor(() => expect((code as HTMLInputElement).value).toBe(""));

    fireEvent.click(screen.getByRole("button", { name: /Print rack labels/ }));
    fireEvent.click(screen.getByRole("button", { name: "Print labels" }));
    fireEvent.click(
      screen.getByRole("dialog", { name: "Rack labels" }).parentElement as HTMLElement,
    );

    fireEvent.click(screen.getByRole("button", { name: /B2/ }));
    fireEvent.change(screen.getByLabelText("Search medicine by name, salt, brand"), {
      target: { value: "drops" },
    });
    fireEvent.click(screen.getByRole("button", { name: /Bulk Drops/ }));
    expect(await screen.findByText("place nope")).toBeTruthy();
    failPlace = false;
    fireEvent.click(screen.getByRole("button", { name: /Bulk Drops/ }));
    await waitFor(() => expect(screen.queryByText("place nope")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Done" }));

    fireEvent.click(screen.getByRole("button", { name: /Crocin Advance/ }));
    fireEvent.change(screen.getByLabelText("Rack location"), { target: { value: "z1" } });
    fireEvent.click(screen.getByRole("button", { name: "Save location" }));
    await waitFor(() => expect(screen.getByLabelText("Rack location")).toBeTruthy());
    fireEvent.click(screen.getAllByRole("button", { name: "Close" }).at(-1) as HTMLElement);

    fireEvent.click(screen.getByRole("button", { name: /Assign locations/ }));
    fireEvent.change(screen.getByLabelText("Rack"), { target: { value: "a" } });
    fireEvent.click(screen.getByRole("checkbox", { name: "Select Bulk Drops" }));
    fireEvent.click(screen.getByRole("button", { name: /Assign to/ }));
    expect(await screen.findByText("bulk nope")).toBeTruthy();
    failBulk = false;
    fireEvent.click(screen.getByRole("button", { name: /Assign to/ }));
    expect(await screen.findByText(/medicine → A/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Location for Bulk Drops"), { target: { value: "d1" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("Bulk Drops → D1")).toBeTruthy();
    click.mockRestore();
  });

  it("uses the plural banner when nothing is stocked", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["racks:read", "racks:export", "racks:create"] },
    });
    const empty = {
      racks: [] as string[],
      products: [
        { ...racks.products[1], productId: "DR81", name: "Second Drops" },
        racks.products[1],
      ],
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () =>
          new Response(JSON.stringify(empty), {
            status: 200,
            headers: { "content-type": "application/json" },
          }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Racks"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <RacksPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("2 medicines have no rack location yet")).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: /Print rack labels/ }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it("shows an empty catalog", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["racks:read", "racks:export"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () =>
          new Response(JSON.stringify({ racks: [], products: [] }), {
            status: 200,
            headers: { "content-type": "application/json" },
          }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Racks"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <RacksPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("No racks yet — create one above.")).toBeTruthy();
  });
});
