import { cleanup, fireEvent, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { ApprovalRequest } from "@/libs/types/approvals";
import { json, openPage, serve } from "../../../test-page";
import { RequestsPage } from "./RequestsPage";

const waiting: ApprovalRequest = {
  id: "request-1",
  type: "payout.pay",
  title: "Pay a pharmacy",
  state: "waiting",
  targetType: "pharmacy",
  targetId: "shop-1",
  amount: "6000.00",
  receiverType: "pharmacy",
  receiverId: "shop-1",
  receiver: "Care Pharmacy",
  reason: "Weekly payout",
  askedById: "account-2",
  askedBy: "Asha",
  askedAt: "2026-12-24T04:00:00Z",
  decidedBy: null,
  decidedAt: null,
  note: null,
  singleAdmin: false,
  runsAt: null,
  expiresAt: "2026-12-27T04:00:00Z",
};
const rates: ApprovalRequest = {
  ...waiting,
  id: "request-2",
  title: "Change the rider rates",
  state: "rejected",
  amount: null,
  receiverType: null,
  receiverId: null,
  receiver: null,
  askedBy: null,
  decidedBy: "Ravi",
  decidedAt: "2026-12-24T05:00:00Z",
  note: "Too high",
};
// The person has lost the role that reads the name.
const lost = { ...waiting, id: "request-3", receiver: null };

function show(rows: ApprovalRequest[], mine: boolean, role: string) {
  const calls = serve(() =>
    json({ rows, page: 1, size: 25, total: rows.length, expiresAfter: 48 }),
  );
  const page = openPage(
    "/list",
    { "/list": <RequestsPage mine={mine} />, "/approvals/:id": <p>The request</p> },
    role,
  );
  return { ...page, calls };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("RequestsPage", () => {
  it("shows an admin what waits, who asked and for how long", async () => {
    const page = show([waiting], false, "admin");
    expect(await screen.findByRole("heading", { name: "Approvals" })).toBeTruthy();
    expect(await screen.findByText("Asha")).toBeTruthy();
    expect(screen.getByText("₹6,000.00")).toBeTruthy();
    expect(screen.getByText(/that nobody decides expires after 48 hours\.$/)).toBeTruthy();
    expect(screen.queryByText(/^Runs by itself/)).toBeNull();
    expect(screen.getByRole("link", { name: "Care Pharmacy" }).getAttribute("href")).toBe(
      "/pharmacies/shop-1",
    );
    expect(page.calls[0]).toEqual(["GET /api/v1/admin/approvals?page=1&size=25&state=waiting"]);
    fireEvent.click(screen.getByRole("link", { name: "Pay a pharmacy" }));
    expect(page.address()).toBe("/approvals/request-1");
  });

  // 03 AC-8
  it("says when a request of the only admin runs", async () => {
    show([{ ...waiting, singleAdmin: true, runsAt: "2026-12-25T04:00:00Z" }], false, "admin");
    expect(await screen.findByText(/^Runs by itself on .*25 Dec 2026/)).toBeTruthy();
  });

  it("shows a person their own requests with the result", async () => {
    const page = show([rates, lost], true, "finance");
    expect(await screen.findByText("Too high")).toBeTruthy();
    expect(screen.getByText(/^Ravi, /)).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "Asked by" })).toBeNull();
    expect(page.calls[0]).toEqual(["GET /api/v1/admin/approvals/mine?page=1&size=25"]);
  });

  it("filters by state and says when nothing is there", async () => {
    const page = show([], false, "admin");
    expect(await screen.findByText("Nothing waits for approval")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Failed" }));
    expect(await screen.findByText("No requests here")).toBeTruthy();
    expect(page.calls.at(-1)).toEqual(["GET /api/v1/admin/approvals?page=1&size=25&state=failed"]);
    cleanup();
    show([], true, "support");
    expect(await screen.findByText("You have asked for nothing yet")).toBeTruthy();
    cleanup();
    show([rates], false, "admin");
    expect(await screen.findByText("Change the rider rates")).toBeTruthy();
  });
});
