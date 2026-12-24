import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { MessagesPage } from "./MessagesPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const base = {
  at: "2026-12-24T04:30:00Z",
  channel: "sms",
  receiver: "•••• 3210",
  error: null,
  recordType: null,
  recordId: null,
  attempts: 1,
  nextTryAt: null,
  endedAt: null,
  usedAt: null,
};
const code = {
  ...base,
  id: "m-1",
  type: "sign_in_code",
  state: "sent",
  usedAt: "2026-12-24T04:31:00Z",
};
const waiting = {
  ...base,
  id: "m-2",
  type: "application_approved",
  channel: "email",
  receiver: "a•••@shop.in",
  state: "waiting",
  error: "Mail server did not answer",
  nextTryAt: "2026-12-24T04:40:00Z",
  recordType: "pharmacy",
  recordId: "0f8fad5b-d9cb-469f-a165-70867728950e",
};
const failed = {
  ...base,
  id: "m-3",
  type: "brand_new_kind",
  state: "failed",
  recordType: "cashout",
  recordId: "staff-1",
};

function show(rows: unknown[], address = "/messages") {
  const calls = serve(() => json({ rows, page: 1, size: 25, total: rows.length }));
  const page = openPage(address, { "/messages": <MessagesPage /> }, "support");
  return { ...page, calls, sent: () => calls.at(-1)![1] as Record<string, unknown> };
}

const phoneField = () => screen.getByLabelText("Phone number or email address");
const search = (value: string) => {
  fireEvent.change(phoneField(), { target: { value } });
  fireEvent.submit(phoneField().closest("form")!);
};

describe("MessagesPage", () => {
  it("shows each message with its state, error and record", async () => {
    const unknown = { ...failed, id: "m-4", type: "rider_wallet", recordType: "new_record" };
    show([code, waiting, failed, { ...unknown, recordId: "new-1" }]);
    const first = within(
      (await screen.findByText("Sign-in code", { selector: "span" })).closest("tr")!,
    );
    expect(first.getByText("Sent")).toBeTruthy();
    expect(first.getByText(/Code used/)).toBeTruthy();
    const second = within(
      screen.getByText("Application approved", { selector: "span" }).closest("tr")!,
    );
    expect(second.getByText("Mail server did not answer")).toBeTruthy();
    expect(second.getByText(/Next try at/)).toBeTruthy();
    expect(second.getByRole("link", { name: "Pharmacy 0f8fad5b" }).getAttribute("href")).toBe(
      `/pharmacies/${waiting.recordId}`,
    );
    const third = within(screen.getByText("Brand new kind", { selector: "span" }).closest("tr")!);
    expect(third.getByText("Cash-out staff-1")).toBeTruthy();
    // Support has no right to the money of riders.
    expect(third.queryByRole("link")).toBeNull();
    const last = within(screen.getByText("Rider wallet", { selector: "span" }).closest("tr")!);
    expect(last.getByText("New record new-1")).toBeTruthy();
    expect(screen.getByText(/codes are never shown here/)).toBeTruthy();
  });

  // 20 AC-3
  it("searches a phone number that never goes into an address", async () => {
    const page = show([code], "/messages?page=2");
    await screen.findByText("Sign-in code", { selector: "span" });
    search("9876543210");
    await vi.waitFor(() => expect(page.sent()).toMatchObject({ phone: "9876543210", page: 1 }));
    expect(await screen.findByText("Sent", { selector: "span" })).toBeTruthy();
    expect(page.address()).toBe("/messages");
    expect(page.calls.every(([line]) => line === "POST /api/v1/admin/messages/search")).toBe(true);

    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    await vi.waitFor(() => expect(page.sent()).toMatchObject({ phone: "" }));
    expect((phoneField() as HTMLInputElement).value).toBe("");
  });

  it("keeps the other filters in the address", async () => {
    const page = show([], "/messages?state=failed");
    expect(await screen.findByText("No failed messages")).toBeTruthy();
    expect(page.sent()).toMatchObject({ state: "failed", channel: "", type: "", record: "" });
    fireEvent.change(screen.getByLabelText("Channel"), { target: { value: "sms" } });
    fireEvent.change(screen.getByLabelText("Message type"), { target: { value: "sign_in_code" } });
    const record = screen.getByLabelText("Record id");
    fireEvent.change(record, { target: { value: "rec-1" } });
    fireEvent.submit(record.closest("form")!);
    await vi.waitFor(() =>
      expect(page.sent()).toMatchObject({ channel: "sms", type: "sign_in_code", record: "rec-1" }),
    );
    expect(page.address()).toContain("record=rec-1");
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    await vi.waitFor(() => expect(page.sent()).toMatchObject({ state: "" }));
  });

  it("says so when there is no message, and when the search is refused", async () => {
    serve((_url, _request, body) =>
      (body as { phone: string }).phone
        ? json({ detail: "Type a full phone number or email address." }, 400)
        : json({ rows: [], page: 1, size: 25, total: 0 }),
    );
    openPage("/messages", { "/messages": <MessagesPage /> }, "support");
    expect(await screen.findByText("No messages yet")).toBeTruthy();
    search("asha@shop.in");
    expect(await screen.findByText("Type a full phone number or email address.")).toBeTruthy();
  });

  it("asks for the whole number after Enter, and never while it is typed", async () => {
    const page = show([code]);
    await screen.findByText("Sign-in code", { selector: "span" });
    fireEvent.change(phoneField(), { target: { value: "98765" } });
    await new Promise((done) => setTimeout(done, 450));
    expect(screen.queryByRole("alert")).toBeNull();
    search("98765");
    expect(screen.getByRole("alert").textContent).toBe(
      "Type the full phone number or email address.",
    );
    expect(page.calls).toHaveLength(1);
    expect(screen.getByText("Sign-in code", { selector: "span" })).toBeTruthy();
  });

  it("keeps a phone number out of the address when it is typed as a record id", async () => {
    const page = show([code]);
    await screen.findByText("Sign-in code", { selector: "span" });
    const record = screen.getByLabelText("Record id");
    fireEvent.change(record, { target: { value: "98765.43210" } });
    await new Promise((done) => setTimeout(done, 450));
    fireEvent.submit(record);
    expect(screen.getByRole("alert").textContent).toMatch(/cannot be searched here/);
    expect(page.address()).toBe("/messages");
    expect(JSON.stringify(page.calls)).not.toContain("98765");
  });

  it("leaves the searched person neither in the store nor on the next visit", async () => {
    const calls = serve((_url, _request, body) =>
      json({ rows: (body as { phone: string }).phone ? [code] : [], page: 1, size: 25, total: 0 }),
    );
    const page = openPage("/messages", { "/messages": <MessagesPage /> }, "support");
    await screen.findByText("No messages yet");
    search("9812345670");
    await screen.findByText("Sign-in code", { selector: "span" });
    const stored = JSON.stringify(page.store.getState());
    expect(stored).not.toContain("9812345670");
    expect(stored).not.toContain(code.receiver);
    await page.go("/elsewhere");
    await page.go("/messages");
    expect(screen.queryByText("Sign-in code", { selector: "span" })).toBeNull();
    await screen.findByText("No messages yet");
    expect(calls.at(-1)![1]).toMatchObject({ phone: "" });
  });

  it("copies the full record id, which the filter needs", async () => {
    const writeText = vi.fn(async (_: string) => {});
    vi.stubGlobal("navigator", { ...navigator, clipboard: { writeText }, onLine: true });
    show([waiting]);
    const copy = await screen.findByRole("button", {
      name: "Copy the full id of Pharmacy 0f8fad5b",
    });
    // The layout cannot be measured here: the short id must not break in the middle.
    expect(screen.getByText("Pharmacy 0f8fad5b").closest(".break-all")).toBeNull();
    fireEvent.click(copy);
    expect(await screen.findByText("Copied")).toBeTruthy();
    expect(writeText).toHaveBeenCalledWith(waiting.recordId);
    writeText.mockRejectedValue(new Error("no"));
    fireEvent.click(copy);
    expect(await screen.findByText(waiting.recordId)).toBeTruthy();
  });

  // Review server Minor 5: support has no right on prescriptions.
  it("names a clinical message only for people with that right", async () => {
    const care = { ...base, id: "m-4", type: "care", state: "sent" };
    const page = show([care], "/messages?type=prescription");
    expect(await screen.findByText("Care message", { selector: "span" })).toBeTruthy();
    expect(page.sent()).toMatchObject({ type: "care" });
    const names = () =>
      [...screen.getByLabelText("Message type").querySelectorAll("option")].map(
        (option) => option.textContent,
      );
    expect(names()).toContain("Care message");
    expect(names()).not.toContain("Medicine request");
    cleanup();
    serve(() => json({ rows: [], page: 1, size: 25, total: 0 }));
    openPage("/messages", { "/messages": <MessagesPage /> }, "admin");
    await screen.findByText("No messages yet");
    expect(names()).toContain("Medicine request");
    expect(names()).not.toContain("Care message");
  });
});
