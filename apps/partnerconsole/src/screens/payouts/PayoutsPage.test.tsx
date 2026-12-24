import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { PayoutsPage } from ".";

const payout = {
  id: "pay-1",
  orderId: "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
  deliveredAt: "2026-12-10T09:00:00Z",
  gross: "500.00",
  goods: "620.00",
  discount: "120.00",
  returned: "50.00",
  commission: "45.00",
  net: "405.00",
  status: "paid",
  paidAt: "2026-12-15T09:00:00Z",
  reference: "UTR123",
  correction: "0.00",
  later: "0.00",
  medmateDiscount: "0.00",
  state: "paid",
  payableFrom: "2026-12-17T09:00:00Z",
};

const page = {
  waitDays: 7,
  bank: { state: "ready", account: { number: "XXXX1234" }, changing: false },
  onHold: false,
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(answer: () => Response | Promise<Response>) {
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
      return answer();
    }),
  );
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PayoutsPage />
      </MemoryRouter>
    </Provider>,
  );
  return urls;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("PayoutsPage", () => {
  it("lists payouts with the amount due and filters them", async () => {
    const due = {
      ...payout,
      id: "pay-2",
      status: "due",
      state: "due",
      paidAt: null,
      reference: null,
    };
    const urls = renderPage(() =>
      json({ ...page, payouts: [payout, due], due: "405.00", page: 1, size: 25, total: 30 }),
    );
    expect(screen.getByText("Loading payouts")).toBeTruthy();
    expect(await screen.findByText("Due to you")).toBeTruthy();
    expect(screen.getAllByText("#AAAAAA")).toHaveLength(2);
    expect(screen.getAllByText("-₹45.00")).toHaveLength(2);
    // The same parts as in the statement. "gross" is only for the console of the first release.
    expect(screen.getByRole("columnheader", { name: "Your discount" })).toBeTruthy();
    expect(screen.getAllByText("₹620.00")).toHaveLength(2);
    expect(screen.getAllByText("-₹120.00")).toHaveLength(2);
    expect(screen.queryByText("₹500.00")).toBeNull();
    expect(screen.getByText("UTR123")).toBeTruthy();
    expect(screen.getAllByText("Paid").length).toBeGreaterThan(1);
    expect(urls[0]).toMatch(
      /\/api\/v1\/pharmacy\/payouts\?from=\d{4}-\d\d-01&to=.*page=1&size=25$/,
    );

    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    await waitFor(() => expect(urls.at(-1)).toContain("page=2"));
    fireEvent.change(screen.getByLabelText("Payout status"), { target: { value: "due" } });
    await waitFor(() => expect(urls.at(-1)).toContain("status=due"));
    expect(urls.at(-1)).toContain("page=1");

    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    const sent = urls.length;
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    expect(urls).toHaveLength(sent);
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-31" } });
    await waitFor(() => expect(urls.at(-1)).toContain("from=2026-01-01&to=2026-01-31"));
  });

  it("shows an empty list and a load error", async () => {
    renderPage(() => json({ ...page, payouts: [], due: "0.00", page: 1, size: 25, total: 0 }));
    expect(await screen.findByText("No payouts in this period.")).toBeTruthy();
    cleanup();
    renderPage(() => json({ detail: "Payouts cannot be read" }, 403));
    expect(await screen.findByText("Payouts cannot be read")).toBeTruthy();
  });

  // 12 rules 4, 8 and 10
  it("says each state, the later changes and when an order becomes payable", async () => {
    const row = { ...payout, paidAt: null, reference: null };
    renderPage(() =>
      json({
        ...page,
        waitDays: 9,
        payouts: [
          { ...row, id: "1", state: "waiting", payableFrom: "2027-01-03T09:00:00Z" },
          { ...row, id: "2", state: "held", correction: "-12.00" },
          { ...row, id: "3", state: "in_payment", later: "-100.00", medmateDiscount: "30.00" },
        ],
        due: "-20.00",
        page: 1,
        size: 25,
        total: 3,
      }),
    );
    expect(await screen.findByText("Payable from 03 Jan 2027")).toBeTruthy();
    expect(screen.getByText("On hold")).toBeTruthy();
    expect(screen.getByText("Being paid")).toBeTruthy();
    expect(screen.getByText("-₹12.00")).toBeTruthy();
    expect(screen.getByText("-₹100.00")).toBeTruthy();
    expect(screen.getByText("₹30.00")).toBeTruthy();
    expect(screen.getByText("-₹20.00")).toBeTruthy();
    expect(screen.getByText(/you owe MedMate/)).toBeTruthy();
    expect(screen.getByText(/9 days after it is delivered/)).toBeTruthy();
    expect(screen.getByText("Bank account for your money: Ready (XXXX1234)")).toBeTruthy();
    expect(screen.queryByText(/No money goes out/)).toBeNull();
  });

  // 12 AC-5
  it("says when the bank details or a hold stop the money", async () => {
    const empty = { payouts: [], due: "0.00", page: 1, size: 25, total: 0 };
    renderPage(() =>
      json({
        ...page,
        ...empty,
        bank: { state: "missing", account: null, changing: false },
        onHold: true,
      }),
    );
    expect(await screen.findByText("Bank account for your money: Missing")).toBeTruthy();
    expect(screen.getByText(/to give or change your bank details/)).toBeTruthy();
    expect(screen.getByText(/a cancelled cheque or a letter from your bank/)).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toContain("on hold");
    cleanup();
    renderPage(() =>
      json({
        ...page,
        ...empty,
        bank: { state: "waiting", account: { number: "XXXX9999" }, changing: true },
      }),
    );
    expect(
      await screen.findByText(
        "Bank account for your money: New details are being checked (XXXX9999)",
      ),
    ).toBeTruthy();
    expect(screen.getByText(/No money goes out until this is settled/)).toBeTruthy();
    expect(screen.queryByText(/cancelled cheque/)).toBeNull();
  });

  it.each([200, 403])("ignores a late answer (%d) to an older filter", async (status) => {
    const answers: ((response: Response) => void)[] = [];
    renderPage(() => new Promise<Response>((resolve) => answers.push(resolve)));
    await waitFor(() => expect(answers).toHaveLength(1));
    fireEvent.change(screen.getByLabelText("Payout status"), { target: { value: "paid" } });
    await waitFor(() => expect(answers).toHaveLength(2));
    const list = { ...page, due: "0.00", page: 1, size: 25, total: 1 };
    answers[1]!(json({ ...list, payouts: [{ ...payout, reference: "NEW" }] }));
    expect(await screen.findByText("NEW")).toBeTruthy();
    await act(async () => {
      answers[0]!(
        json({ ...list, detail: "OLD", payouts: [{ ...payout, reference: "OLD" }] }, status),
      );
      await new Promise((resolve) => setTimeout(resolve, 20));
    });
    expect(screen.getByText("NEW")).toBeTruthy();
    expect(screen.queryByText("OLD")).toBeNull();
  });
});
