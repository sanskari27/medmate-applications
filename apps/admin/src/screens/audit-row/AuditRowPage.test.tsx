import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { AuditRowPage } from "./AuditRowPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const detail = {
  row: {
    id: "row-1",
    at: "2026-12-24T04:30:00Z",
    personId: "staff-1",
    person: "Nia",
    roles: ["compliance"],
    action: "pharmacy.lock",
    recordType: "pharmacy",
    recordId: "pharm-1",
    recordName: "City Care",
    reasonCode: "licence_ended",
    reasonLabel: "Drug licence ended",
    reason: "Ended in May",
    mark: "single_admin",
    phase: null,
  },
  before: { locked: false },
  after: { locked: true },
  names: {},
  approvalId: null,
  bulkId: null,
  requestId: "request-1",
  networkAddress: "10.0.0.7",
};

function show(body: unknown, status = 200) {
  serve(() => json(body, status));
  openPage("/audit/row-1", { "/audit/:auditId": <AuditRowPage /> }, "compliance");
}

describe("AuditRowPage", () => {
  // 02 AC-1, AUD-4
  it("shows who changed what, why, and the values side by side", async () => {
    show(detail);
    expect(await screen.findByRole("heading", { level: 1, name: "Block pharmacy" })).toBeTruthy();
    expect(screen.getByText("Nia · Compliance")).toBeTruthy();
    expect(screen.getByRole("link", { name: "City Care" })).toBeTruthy();
    expect(screen.getByText("pharm-1")).toBeTruthy();
    expect(screen.getByText("Drug licence ended")).toBeTruthy();
    expect(screen.getByText("Ended in May")).toBeTruthy();
    expect(screen.getByText("One admin alone")).toBeTruthy();
    expect(screen.getByText("10.0.0.7")).toBeTruthy();
    const row = screen.getByRole("rowheader", { name: "Locked" }).closest("tr")!;
    expect(
      within(row)
        .getAllByRole("cell")
        .map((cell) => cell.textContent),
    ).toEqual(["No", "Yes"]);
  });

  it("explains a started row and a row without values", async () => {
    const row = {
      ...detail.row,
      phase: "started",
      mark: null,
      reasonCode: null,
      reasonLabel: null,
      reason: null,
    };
    show({ ...detail, row, before: null, after: null });
    expect(await screen.findByText(/was written before the change/)).toBeTruthy();
    expect(screen.getByText("No values are stored for this action.")).toBeTruthy();
  });

  it("copies the full record id, or asks to select it", async () => {
    const writeText = vi.fn().mockResolvedValueOnce(undefined).mockRejectedValueOnce(new Error());
    vi.stubGlobal("navigator", { ...navigator, clipboard: { writeText } });
    show(detail);
    const copy = await screen.findByRole("button", { name: "Copy record id" });
    fireEvent.click(copy);
    expect(await screen.findByText("Copied")).toBeTruthy();
    expect(writeText).toHaveBeenCalledWith("pharm-1");
    fireEvent.click(copy);
    expect(await screen.findByText("Select the text to copy it.")).toBeTruthy();
  });

  it("names the people in the values and says that a change failed", async () => {
    const id = "0f8fad5b-d9cb-469f-a165-70867728950e";
    show({
      ...detail,
      approvalId: "request-1",
      row: { ...detail.row, phase: "failed" },
      before: { riderId: id },
      after: null,
      names: { [id]: "Ravi" },
    });
    expect(await screen.findByText(/This change failed/)).toBeTruthy();
    expect(screen.getByText("Ravi (0f8fad5b)")).toBeTruthy();
    // Compliance reads the id. Only an admin opens the request.
    expect(screen.queryByRole("link", { name: "request-1" })).toBeNull();
  });

  it("says why a row did not open", async () => {
    show({ detail: "Audit row was not found" }, 404);
    expect(await screen.findByText("Audit row was not found")).toBeTruthy();
  });
});
