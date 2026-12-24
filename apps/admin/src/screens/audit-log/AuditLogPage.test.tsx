import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { lastDays } from "@/libs/utils/audit/model";
import { AuditLogPage } from "./AuditLogPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const block = {
  id: "row-1",
  at: "2026-12-24T04:30:00Z",
  personId: "staff-1",
  person: "Ada",
  roles: ["admin"],
  action: "pharmacy.lock",
  recordType: "pharmacy",
  recordId: "0f8fad5b-d9cb-469f-a165-70867728950e",
  recordName: "City Care",
  reasonCode: null,
  reasonLabel: null,
  reason: "Licence ended",
  mark: null,
  phase: null,
};
const system = {
  ...block,
  id: "row-2",
  personId: null,
  person: "System",
  roles: [],
  action: "catalog.change",
  recordType: "product",
  recordId: "0f8fad5b-d9cb-469f-a165-70867728950f",
  recordName: null,
  reason: null,
  mark: "system",
  phase: "started",
};

function show(rows: unknown[], address = "/audit") {
  const calls = serve(() => json({ rows, page: 1, size: 25, total: rows.length }));
  const page = openPage(address, { "/audit": <AuditLogPage /> }, "compliance");
  return { ...page, last: () => new URL(`http://x${calls.at(-1)![0].slice(4)}`).searchParams };
}

describe("AuditLogPage", () => {
  // 02 AC-1
  it("shows the person, the time, the record and the reason of each change", async () => {
    const page = show([block, system]);
    const link = await screen.findByRole("link", { name: "Block pharmacy" });
    const row = within(link.closest("tr")!);
    expect(row.getByText("Ada")).toBeTruthy();
    expect(row.getByText("Admin")).toBeTruthy();
    expect(row.getByText("24 Dec 2026, 10:00 am")).toBeTruthy();
    expect(row.getByText("Licence ended")).toBeTruthy();
    expect(row.getByRole("link", { name: "City Care" }).getAttribute("href")).toBe(
      `/pharmacies/${block.recordId}`,
    );
    const other = within(screen.getByRole("link", { name: "Change catalogue" }).closest("tr")!);
    expect(other.getAllByText("System")).toHaveLength(2);
    expect(other.getByText("Started")).toBeTruthy();
    expect(other.getByText("0f8fad5b")).toBeTruthy();
    expect(Object.fromEntries(page.last())).toEqual({ ...lastDays(30), page: "1", size: "25" });
    fireEvent.click(row.getByText("Licence ended"));
    expect(page.address()).toBe("/audit/row-1");
  });

  it("keeps every filter in the address and always asks for days", async () => {
    const page = show([]);
    expect(await screen.findByText("No changes in the last 30 days")).toBeTruthy();
    for (const [label, value] of [
      ["Action", "payout.paid"],
      ["Record", "payout"],
      ["Mark", "bulk"],
      ["From", "2026-10-01"],
      ["To", "2026-12-01"],
    ]) {
      fireEvent.change(screen.getByLabelText(label!), { target: { value } });
    }
    for (const [label, value] of [
      ["Person", "Ada"],
      ["Record id", "payout-1"],
    ]) {
      fireEvent.change(screen.getByLabelText(label!), { target: { value } });
      fireEvent.submit(screen.getByLabelText<HTMLInputElement>(label!).form!);
    }
    expect(await screen.findByText("No changes match these filters")).toBeTruthy();
    expect(Object.fromEntries(page.last())).toEqual({
      from: "2026-10-01",
      to: "2026-12-01",
      person: "Ada",
      action: "payout.paid",
      recordType: "payout",
      recordId: "payout-1",
      mark: "bulk",
      page: "1",
      size: "25",
    });
    expect(page.address()).toContain("recordId=payout-1");
    // A longer period cannot be chosen, the other day moves along.
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    expect(page.last().get("to")).toBe("2026-04-02");
  });

  it("falls back to the last 30 days when the address is wrong", async () => {
    const page = show([], "/audit?from=yesterday&to=2026-02-31");
    expect(await screen.findByText("No changes match these filters")).toBeTruthy();
    expect(Object.fromEntries(page.last())).toEqual({ ...lastDays(30), page: "1", size: "25" });
  });

  it("says why the log did not load", async () => {
    serve(() => json({ detail: "Choose at most 92 days." }, 400));
    openPage("/audit?from=2025-01-01", { "/audit": <AuditLogPage /> }, "admin");
    expect(await screen.findByText("Choose at most 92 days.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Try again" })).toBeTruthy();
  });

  it.each(["Record id", "Person"])("keeps a phone number out of the address: %s", async (label) => {
    const page = show([block]);
    await screen.findByRole("link", { name: "Block pharmacy" });
    const record = screen.getByLabelText(label);
    fireEvent.change(record, { target: { value: "98765.43210" } });
    fireEvent.submit(record);
    expect(screen.getByRole("alert").textContent).toMatch(/cannot be searched here/);
    expect(page.address()).toBe("/audit");
    expect(page.last().toString()).not.toContain("98765");
  });
});
