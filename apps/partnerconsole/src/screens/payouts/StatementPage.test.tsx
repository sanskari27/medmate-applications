import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { StatementPage } from ".";

const zero = {
  goods: "0.00",
  discount: "0.00",
  returned: "0.00",
  commission: "0.00",
  correction: "0.00",
};

function statement(url: string) {
  const query = new URL(url, "http://localhost").searchParams;
  return {
    pharmacy: "Ada Medicals",
    from: query.get("from"),
    to: query.get("to"),
    opening: "100.00",
    closing: "-7.00",
    movements: [
      {
        id: "m1",
        at: "2026-12-10T09:00:00Z",
        kind: "order",
        orderId: "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
        parts: { ...zero, goods: "500.00", amount: "500.00" },
        balance: "600.00",
        reference: null,
        paidOn: null,
      },
      {
        id: "m2",
        at: "2026-12-12T09:00:00Z",
        kind: "payment",
        orderId: null,
        parts: { ...zero, amount: "-607.00" },
        balance: "-7.00",
        reference: "UTR9",
        paidOn: "2026-12-12",
      },
      {
        id: "m3",
        at: "2026-12-13T09:00:00Z",
        kind: "payment_failed",
        orderId: null,
        parts: { ...zero, amount: "607.00" },
        balance: "600.00",
        reference: "UTR9",
        paidOn: null,
      },
    ],
    taxes: [
      { name: "GST TCS", amount: null },
      { name: "Income tax TDS", amount: "1.00" },
    ],
  };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(answer: (url: string) => Response | Promise<Response>) {
  const urls: string[] = [];
  writeSession({
    accessToken: "access",
    refreshToken: "refresh",
    expiresIn: 900,
    account: {
      id: "account-id",
      accountType: "pharmacy",
      phone: "+919876543210",
      displayName: "Ada",
      pharmacyId: "pharmacy-1",
      pharmacyRole: "owner",
      verificationStatus: "approved",
      rejection: null,
      subtypes: [],
      permissions: [],
      pinSetupRequired: false,
    },
  });
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      urls.push(String(input));
      return answer(String(input));
    }),
  );
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <StatementPage />
      </MemoryRouter>
    </Provider>,
  );
  return urls;
}

const button = (name: string) => screen.getByRole("button", { name }) as HTMLButtonElement;

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  sessionStorage.clear();
});

describe("StatementPage", () => {
  // 12 "Screens and data": the pharmacy sees the same statement as finance.
  it("shows the server's balances, movements and taxes, then downloads and prints", async () => {
    URL.createObjectURL = vi.fn(() => "blob:x");
    URL.revokeObjectURL = vi.fn();
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
    const print = vi.fn();
    vi.stubGlobal("print", print);
    const urls = renderPage((url) =>
      url.includes("/export") ? new Response("date,line\n") : json(statement(url)),
    );
    expect(screen.getByText("Loading the statement")).toBeTruthy();
    expect(await screen.findByText(/Ada Medicals/)).toBeTruthy();
    expect(screen.getByText("₹100.00")).toBeTruthy();
    expect(screen.getByText("-₹607.00")).toBeTruthy();
    expect(screen.getAllByText("-₹7.00")).toHaveLength(2);
    expect(screen.getByText("Order delivered")).toBeTruthy();
    expect(screen.getByText("Paid to you")).toBeTruthy();
    expect(screen.getAllByText("UTR9")).toHaveLength(2);
    expect(screen.getByText("Payment came back")).toBeTruthy();
    expect(screen.getByText("GST TCS: not worked out yet")).toBeTruthy();
    expect(screen.getByText("Income tax TDS: ₹1.00")).toBeTruthy();

    fireEvent.click(button("Print"));
    expect(print).toHaveBeenCalled();
    fireEvent.click(button("Download CSV"));
    await waitFor(() => expect(click).toHaveBeenCalled());
    expect(urls.at(-1)).toMatch(/\/payouts\/statement\/export\?from=\d{4}-\d\d-01&to=/);
  });

  it("reloads for a chosen period and says when the download fails", async () => {
    const urls = renderPage((url) =>
      url.includes("/export") ? json({ detail: "Choose fewer days." }, 400) : json(statement(url)),
    );
    await screen.findByText(/Ada Medicals/);
    fireEvent.click(button("Download CSV"));
    expect(await screen.findByText("Choose fewer days.")).toBeTruthy();

    fireEvent.click(button("Date range"));
    fireEvent.click(button("Custom"));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    expect(button("Print").disabled).toBe(true);
    expect(screen.getByText("Choose the first and the last day.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-31" } });
    // The old figures are gone, and the page says why it is empty.
    expect(screen.getByText("Loading the statement")).toBeTruthy();
    expect(await screen.findByText(/01 Jan 2026 to 31 Jan 2026/)).toBeTruthy();
    expect(screen.queryByText("Choose the first and the last day.")).toBeNull();
    expect(urls.at(-1)).toContain("from=2026-01-01&to=2026-01-31");
  });

  it.each([200, 403])("ignores a late answer (%d) to an older period", async (status) => {
    const answers: (() => void)[] = [];
    const urls = renderPage(
      (url) =>
        new Promise<Response>((resolve) => {
          const first = answers.length === 0;
          answers.push(() =>
            resolve(first && status === 403 ? json({ detail: "OLD" }, 403) : json(statement(url))),
          );
        }),
    );
    await waitFor(() => expect(answers).toHaveLength(1));
    fireEvent.click(button("Date range"));
    fireEvent.click(button("Custom"));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-31" } });
    await waitFor(() => expect(urls.at(-1)).toContain("from=2026-01-01&to=2026-01-31"));
    // The page never stands empty without a word.
    expect(screen.getByText("Loading the statement")).toBeTruthy();
    answers.at(-1)!();
    expect(await screen.findByText(/01 Jan 2026 to 31 Jan 2026/)).toBeTruthy();
    await act(async () => {
      answers[0]!();
      await new Promise((resolve) => setTimeout(resolve, 20));
    });
    expect(screen.getByText(/01 Jan 2026 to 31 Jan 2026/)).toBeTruthy();
    expect(screen.queryByText("OLD")).toBeNull();
  });

  it("shows an empty period and a load error", async () => {
    renderPage((url) => json({ ...statement(url), movements: [] }));
    expect(await screen.findByText("Nothing happened in this period.")).toBeTruthy();
    cleanup();
    renderPage(() => json({ detail: "Payouts cannot be read" }, 403));
    expect(await screen.findByText("Payouts cannot be read")).toBeTruthy();
    expect(button("Download CSV").disabled).toBe(true);
  });
});
