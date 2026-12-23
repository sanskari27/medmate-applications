import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { ExpenseList } from "@/libs/utils/expensesUtils/model";
import { ExpensesPage } from "./ExpensesPage";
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
    permissions: ["expenses:read"],
    pinSetupRequired: false,
  },
};

const empty = {
  expenses: [],
  summary: { count: 0, total: "0.00", gst: "0.00" },
  categories: ["Rent Expense"],
  page: 1,
  size: 25,
  total: 0,
} satisfies ExpenseList;

const listed = {
  expenses: [
    {
      number: "EXP-1001",
      spentOn: "2026-01-15",
      party: "Landlord",
      category: "Rent Expense",
      paymentMode: "cash" as const,
      amount: "118.00",
      gst: 18,
      note: null,
    },
  ],
  summary: { count: 1, total: "118.00", gst: "18.00" },
  categories: ["Rent Expense"],
  page: 1,
  size: 25,
  total: 1,
} satisfies ExpenseList;

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(permissions: string[], body: ExpenseList = empty) {
  writeSession({ ...session, account: { ...session.account, permissions } });
  const requested: string[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const request = input instanceof Request ? input : new Request(input, init);
      requested.push(`${request.method} ${request.url}`);
      if (request.method === "POST") {
        return new Response(JSON.stringify({ expense: listed.expenses[0] }), {
          status: 201,
          headers: { "content-type": "application/json" },
        });
      }
      if (request.url.includes("/export")) {
        return new Response(
          "number,spentOn,party,category,paymentMode,amount,gst,gstAmount,note\nEXP-1001,2026-01-15,Landlord,Rent Expense,cash,118.00,18,18.00,\n",
          { status: 200, headers: { "content-type": "text/csv" } },
        );
      }
      return new Response(JSON.stringify(body), {
        status: 200,
        headers: { "content-type": "application/json" },
      });
    }),
  );
  vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:expenses");
  vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
  render(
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
          <ExpensesPage />
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
  return requested;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  sessionStorage.clear();
});

describe("ExpensesPage", () => {
  it("shows the summary cards and the empty filter", async () => {
    const requested = renderPage(["expenses:read"]);
    expect(await screen.findByText("No expenses match the current filter.")).toBeTruthy();
    expect(screen.getByText("Expenses")).toBeTruthy();
    expect(screen.getByText("Total spend")).toBeTruthy();
    expect(screen.getByText("GST (ITC eligible)")).toBeTruthy();
    expect(screen.getAllByText("This Month")).toHaveLength(1);
    expect(screen.queryByRole("button", { name: "Create expense" })).toBeNull();
    await waitFor(() => expect(requested.some((url) => url.includes("size=25"))).toBe(true));
  });

  it("downloads the filtered register without a page", async () => {
    const requested = renderPage(["expenses:read", "expenses:create"], listed);
    expect(await screen.findByText("EXP-1001")).toBeTruthy();
    expect(screen.getAllByText("₹118.00").length).toBeGreaterThan(0);
    expect(screen.getByText("Total · 1 expenses")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() =>
      expect(
        requested.some(
          (url) => url.includes("/pharmacy/expenses/export") && !url.includes("page="),
        ),
      ).toBe(true),
    );
  });

  it("closes the dialog after an expense is saved", async () => {
    renderPage(["expenses:create", "expenses:read"], listed);
    fireEvent.click(await screen.findByRole("button", { name: "Create expense" }));
    const dialog = await screen.findByRole("dialog", { name: "Create expense" });
    fireEvent.change(screen.getByLabelText("Paid to (party)"), { target: { value: "Landlord" } });
    fireEvent.change(screen.getByLabelText("Amount ₹ (incl. GST)"), { target: { value: "118" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Create expense" }));
    await waitFor(() =>
      expect(screen.queryByRole("dialog", { name: "Create expense" })).toBeNull(),
    );
  });

  it("changes the period, category, and search, then downloads a pdf", async () => {
    renderPage(["expenses:read", "expenses:create"], { ...listed, total: 30 });
    expect(await screen.findByText("EXP-1001")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Today" }));
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-31" } });
    fireEvent.change(screen.getByLabelText("Expense category"), {
      target: { value: "Rent Expense" },
    });
    fireEvent.change(screen.getByLabelText("Expense category"), { target: { value: "all" } });
    fireEvent.change(screen.getByLabelText("Search expenses"), { target: { value: "rent" } });
    fireEvent.click(screen.getByRole("button", { name: "PDF" }));
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    fireEvent.click(screen.getByRole("button", { name: "Create expense" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("shows download and create failures", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["expenses:read", "expenses:create"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : new Request(input, init);
        if (request.method === "POST") return json({ detail: "Nope" }, 400);
        if (request.url.includes("/export")) return json({ detail: "Nope" }, 500);
        return json(listed);
      }),
    );
    render(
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
            <ExpensesPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("EXP-1001")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    expect((await screen.findAllByText("Nope")).length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole("button", { name: "PDF" }));
    expect((await screen.findAllByText("Nope")).length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole("button", { name: "Create expense" }));
    fireEvent.change(screen.getByLabelText("Paid to (party)"), { target: { value: "Landlord" } });
    fireEvent.change(screen.getByLabelText("Amount ₹ (incl. GST)"), { target: { value: "118" } });
    fireEvent.click(screen.getAllByRole("button", { name: "Create expense" }).at(-1)!);
    expect((await screen.findAllByText("Nope")).length).toBeGreaterThan(0);
  });

  it("shows gst, notes, and payment pills on the register", async () => {
    renderPage(["expenses:read"], {
      ...listed,
      expenses: [
        listed.expenses[0]!,
        {
          ...listed.expenses[0]!,
          number: "EXP-1002",
          paymentMode: "upi",
          gst: 0,
          note: "Monthly rent for the shop floor",
        },
        { ...listed.expenses[0]!, number: "EXP-1003", paymentMode: "card" },
        { ...listed.expenses[0]!, number: "EXP-1004", paymentMode: "cod" },
      ],
      summary: { count: 4, total: "472.00", gst: "18.00" },
      total: 4,
    });
    expect(await screen.findByText("EXP-1002")).toBeTruthy();
    expect(screen.getByText("Monthly rent for the shop floor")).toBeTruthy();
    expect(screen.getAllByText("18%").length).toBeGreaterThan(0);
    expect(screen.getByText("0%")).toBeTruthy();
    expect(screen.getByText("UPI")).toBeTruthy();
    expect(screen.getByText("Card")).toBeTruthy();
    expect(screen.getByText("Cash on Delivery")).toBeTruthy();
    expect(screen.getByText("Total · 4 expenses")).toBeTruthy();
  });

  it("voids an expense with a reason and saves the opening cash", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["expenses:read", "expenses:create"] },
    });
    const posts: string[] = [];
    let voided = false;
    let fails = true;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        if (init?.method === "POST") {
          posts.push(`${String(input)} ${String(init.body)}`);
          if (fails) return json({ detail: "Try later" }, 503);
          voided = true;
          return json({ success: true, data: null, message: null, code: null });
        }
        return json(
          voided
            ? {
                ...listed,
                expenses: [{ ...listed.expenses[0], voidReason: "Typed twice" }],
                summary: { count: 0, total: "0.00", gst: "0.00" },
              }
            : listed,
        );
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Expenses"
              sub=""
              rail
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <ExpensesPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Opening cash" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("button", { name: "Opening cash" }));
    const cash = within(screen.getByRole("dialog", { name: "Opening cash" }));
    const save = cash.getByRole("button", { name: "Save opening cash" }) as HTMLButtonElement;
    expect(save.disabled).toBe(true);
    fireEvent.change(cash.getByLabelText("Day"), { target: { value: "2026-01-15" } });
    fireEvent.change(cash.getByLabelText("Counted cash ₹"), { target: { value: "500.50" } });
    fireEvent.click(save);
    expect(await cash.findByText("Try later")).toBeTruthy();
    fails = false;
    fireEvent.click(save);
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(posts.at(-1)).toContain('/pharmacy/opening-cash {"amount":"500.50","day":"2026-01-15"}');

    fireEvent.click(screen.getByRole("button", { name: "Void EXP-1001" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("button", { name: "Void EXP-1001" }));
    const dialog = within(screen.getByRole("dialog", { name: "Void EXP-1001" }));
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Typed twice" } });
    fails = true;
    fireEvent.click(dialog.getByRole("button", { name: "Void expense" }));
    expect(await dialog.findByText("Try later")).toBeTruthy();
    fails = false;
    fireEvent.click(dialog.getByRole("button", { name: "Void expense" }));
    expect(await screen.findByText("Voided · Typed twice")).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(posts.at(-1)).toContain('/pharmacy/expenses/EXP-1001/void {"reason":"Typed twice"}');
    expect(screen.queryByRole("button", { name: "Void EXP-1001" })).toBeNull();
  });

  it("shows a list error and a total that is still being counted", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["expenses:read"] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Down" }, 500)),
    );
    render(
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
            <ExpensesPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Down")).toBeTruthy();
    cleanup();
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["expenses:read"] },
    });
    const partial = {
      ...listed,
      summary: { count: 1, gst: "18.00" },
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(partial)),
    );
    render(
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
            <ExpensesPage />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("EXP-1001")).toBeTruthy();
    expect(screen.getAllByText("₹0.00").length).toBeGreaterThan(0);
  });
});
