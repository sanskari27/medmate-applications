import { cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../../test-page";
import { lastDays, periodUntil } from "@/libs/utils/audit/model";
import { RecordHistory } from "./RecordHistory";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

it("shows the changes of one record and steps back in time", async () => {
  const row = {
    id: "row-1",
    at: "2026-12-24T04:30:00Z",
    personId: "staff-1",
    person: "Ada",
    roles: ["admin"],
    action: "order.cancel",
    recordType: "order",
    recordId: "order-1",
    recordName: null,
    reasonCode: null,
    reasonLabel: null,
    reason: "Shop closed",
    mark: null,
    phase: null,
  };
  const today = lastDays(1).to;
  const calls = serve((url) => {
    const rows = url.searchParams.get("to") === today ? [row] : [];
    return json({ rows, page: 1, size: 25, total: rows.length });
  });
  const history = <RecordHistory type="order" id="order-1" />;
  const page = openPage("/orders/order-1?tab=history", { "/orders/:id": history });
  expect(await screen.findByRole("link", { name: "Cancel order" })).toBeTruthy();
  expect(screen.queryByRole("columnheader", { name: "Record" })).toBeNull();
  const { from } = periodUntil(today);
  expect(calls[0]![0]).toBe(
    `GET /api/v1/admin/audit?from=${from}&to=${today}&recordType=order&recordId=order-1&page=1&size=25`,
  );
  expect(screen.queryByRole("button", { name: "Newest changes" })).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Older changes" }));
  expect(await screen.findByText("No changes in this period")).toBeTruthy();
  expect(page.address()).toContain("tab=history&until=");
  fireEvent.click(screen.getByRole("button", { name: "Newest changes" }));
  await waitFor(() => expect(page.address()).toBe("/orders/order-1?tab=history"));
  expect(await screen.findByRole("link", { name: "Cancel order" })).toBeTruthy();
});

it.each(["abc", "2026-02-31", ""])("shows the newest changes for ?until=%s", async (until) => {
  const calls = serve(() => json({ rows: [], page: 1, size: 25, total: 0 }));
  const history = <RecordHistory type="order" id="order-1" />;
  openPage(`/orders/order-1?until=${until}`, { "/orders/:id": history });
  expect(await screen.findByText("No changes in this period")).toBeTruthy();
  expect(calls[0]![0]).toContain(`&to=${lastDays(1).to}&`);
  expect(screen.queryByRole("button", { name: "Newest changes" })).toBeNull();
});
