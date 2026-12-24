import { cleanup, fireEvent, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { PrescriptionsPage } from "./PrescriptionsPage";

const pending = {
  id: "rx-1",
  customerPhone: "+919811111111",
  fileName: "rx.pdf",
  contentType: "application/pdf",
  status: "pending",
  createdAt: "2026-11-20T10:00:00Z",
  reviewedAt: null,
};

function show(uploads: unknown[], total = uploads.length) {
  const calls = serve(() => json({ uploads, page: 1, size: 25, total }));
  return {
    calls,
    ...openPage("/prescriptions", { "/prescriptions": <PrescriptionsPage /> }, "pharmacist"),
  };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("PrescriptionsPage", () => {
  it("lists the waiting uploads with their age and opens one", async () => {
    const page = show([pending, { ...pending, id: "rx-2", status: "approved" }], 26);
    expect(await screen.findAllByText("rx.pdf")).toHaveLength(2);
    expect(screen.getByText("26 prescriptions")).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Waiting for" })).toBeTruthy();
    expect(page.calls).toEqual([
      ["GET /api/v1/prescription-uploads?page=1&size=25&status=pending"],
    ]);
    fireEvent.click(screen.getAllByText("rx.pdf")[0]!);
    expect(page.address()).toBe("/prescriptions/rx-1");
  });

  it("shows an empty queue, and keeps the status in the address", async () => {
    const page = show([]);
    expect(await screen.findByText("No prescription is waiting")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Approved" }));
    expect(await screen.findByText("No prescriptions here")).toBeTruthy();
    expect(page.address()).toBe("/prescriptions?status=approved");
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    expect(await screen.findByText("0 prescriptions")).toBeTruthy();
    expect(page.calls.at(-1)).toEqual(["GET /api/v1/prescription-uploads?page=1&size=25"]);
  });
});
