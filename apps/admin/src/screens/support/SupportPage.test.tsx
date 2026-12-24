import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { SupportPage } from "./SupportPage";

const waiting = {
  id: "case-1",
  ticketNumber: "TKT-4",
  pharmacyId: "pharmacy-1",
  pharmacyName: "Sri Sai Medicals",
  subject: "GST rate",
  category: "Billing",
  status: "waiting",
  assigneeId: null,
  assigneeName: null,
  createdAt: "2026-11-12T10:00:00Z",
  resolvedAt: null,
};
const customer = {
  ...waiting,
  id: "case-2",
  ticketNumber: "TKT-5",
  pharmacyId: null,
  pharmacyName: null,
  openedByName: "Ria",
  subject: "Refund",
  assigneeName: "Nia",
};

const sockets: Socket[] = [];
class Socket {
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: string }) => void) | null = null;
  onclose: (() => void) | null = null;
  constructor() {
    sockets.push(this);
  }
  send() {}
  close() {}
}

function show(cases: unknown[], total = cases.length, role = "support") {
  const calls = serve(() => json({ cases, page: 1, size: 25, total }));
  return { calls, ...openPage("/support", { "/support": <SupportPage /> }, role) };
}

beforeEach(() => void vi.stubGlobal("WebSocket", Socket));
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("SupportPage", () => {
  it("lists the waiting cases with their age and opens one", async () => {
    const page = show([waiting, customer], 30);
    expect(await screen.findByText("30 cases")).toBeTruthy();
    expect(page.calls).toEqual([["GET /api/v1/support/cases?page=1&size=25&status=waiting"]]);
    expect(screen.getByRole("columnheader", { name: "Waiting for" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "Sri Sai Medicals" }).getAttribute("href")).toBe(
      "/pharmacies/pharmacy-1",
    );
    expect(screen.getByText("Unassigned")).toBeTruthy();
    expect(screen.getByText("Nia")).toBeTruthy();
    expect(screen.getByText("Ria")).toBeTruthy();
    fireEvent.click(screen.getByText("TKT-4"));
    expect(page.address()).toBe("/support/cases/case-1");
  });

  it("keeps the status in the address", async () => {
    const page = show([]);
    expect(await screen.findByText("No case is waiting")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    expect(await screen.findByText("No cases here")).toBeTruthy();
    expect(page.address()).toBe("/support?status=all");
    expect(page.calls.at(-1)).toEqual(["GET /api/v1/support/cases?page=1&size=25"]);
    cleanup();
    show([{ ...waiting, status: "open" }]);
    fireEvent.click(await screen.findByRole("button", { name: "Open" }));
    expect(await screen.findByRole("columnheader", { name: "Opened" })).toBeTruthy();
  });

  it("loads again when the server says that a case changed", async () => {
    const page = show([waiting]);
    await screen.findByText("GST rate");
    act(() => sockets.at(-1)!.onmessage!({ data: JSON.stringify({ type: "case.updated" }) }));
    await waitFor(() => expect(page.calls).toHaveLength(2));
  });

  it("shows why it did not load", async () => {
    serve(() => json({ detail: "Could not load support" }, 500));
    openPage("/support", { "/support": <SupportPage /> });
    expect(await screen.findByText("Could not load support")).toBeTruthy();
  });
});
