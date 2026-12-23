import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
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
  returned: "50.00",
  commission: "45.00",
  net: "405.00",
  status: "paid",
  paidAt: "2026-12-15T09:00:00Z",
  reference: "UTR123",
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
    const due = { ...payout, id: "pay-2", status: "due", paidAt: null, reference: null };
    const urls = renderPage(() =>
      json({ payouts: [payout, due], due: "405.00", page: 1, size: 25, total: 30 }),
    );
    expect(screen.getByText("Loading payouts")).toBeTruthy();
    expect(await screen.findByText("Due to you")).toBeTruthy();
    expect(screen.getAllByText("#AAAAAA")).toHaveLength(2);
    expect(screen.getAllByText("₹45.00")).toHaveLength(2);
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
    renderPage(() => json({ payouts: [], due: "0.00", page: 1, size: 25, total: 0 }));
    expect(await screen.findByText("No payouts in this period.")).toBeTruthy();
    cleanup();
    renderPage(() => json({ detail: "Payouts cannot be read" }, 403));
    expect(await screen.findByText("Payouts cannot be read")).toBeTruthy();
  });
});
