import { cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import type { PaymentRow } from "@/libs/types/payouts";
import { json, openPage, serve } from "../../../test-page";
import { payment } from "../../../test-payouts";
import { PaymentsPage } from "./PaymentsPage";

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => "blob:csv");
  URL.revokeObjectURL = vi.fn();
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

function show(rows: PaymentRow[], address = "/payouts/payments") {
  const calls = serve((url) =>
    url.pathname.endsWith("/export")
      ? new Response("id", { headers: { "content-type": "text/csv" } })
      : json({ rows, page: 1, size: 25, total: rows.length }),
  );
  return { calls, ...openPage(address, { "/payouts/payments": <PaymentsPage /> }, "compliance") };
}

it("lists every payment with its state, people and reference", async () => {
  const page = show([
    payment({
      status: "paid",
      reference: "UTR 1",
      approvedBy: "Ravi",
      paidOn: "2026-12-24",
      preparedBy: null,
    }),
    payment({ id: "pay-2", pharmacy: null }),
  ]);
  expect((await screen.findByRole("link", { name: "Shop a" })).getAttribute("href")).toBe(
    "/payouts/payments/pay-1",
  );
  for (const text of ["UTR 1", "Ravi", "24 Dec 2026"]) expect(screen.getByText(text)).toBeTruthy();
  fireEvent.click(screen.getByText("UTR 1"));
  await waitFor(() => expect(page.address()).toBe("/payouts/payments/pay-1"));
});

// 12, failure cases: the transfer may not have been made yet.
it("marks a payment whose pharmacy has newer bank details", async () => {
  show([
    payment({
      status: "sent",
      newBank: { madeFor: "•••• 9012", state: "waiting", recordedAt: "2026-12-24T04:00:00Z" },
    }),
    payment({ id: "pay-2", status: "sent" }),
  ]);
  expect(
    await screen.findAllByText(/^Made for •••• 9012, but the bank details changed/),
  ).toHaveLength(1);
});

it("searches a reference without writing it into the address, and exports the same list", async () => {
  const page = show([], "/payouts/payments?pharmacyId=a&status=sent");
  expect(await screen.findByText(/Only the payments of one pharmacy/)).toBeTruthy();
  const search = screen.getByRole("searchbox", { name: "Search by reference" });
  fireEvent.change(search, { target: { value: "9876543210" } });
  fireEvent.submit(search.closest("form")!);
  await waitFor(() => expect(page.calls.at(-1)![0]).toContain("reference=9876543210"));
  expect(page.address()).not.toContain("98765");
  fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
  await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
  expect(page.calls.at(-1)).toEqual([
    "GET /api/v1/admin/payouts/payments/export?status=sent&pharmacyId=a&reference=9876543210",
  ]);
  fireEvent.click(screen.getAllByRole("button", { name: "Clear filters" })[0]!);
  await waitFor(() => expect(page.address()).toBe("/payouts/payments?status=sent"));
  expect(await screen.findByText("No payment here")).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Failed" }));
  await waitFor(() => expect(page.address()).toBe("/payouts/payments?status=failed"));
});
