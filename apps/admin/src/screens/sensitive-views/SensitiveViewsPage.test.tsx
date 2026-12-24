import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { SensitiveViewsPage } from "./SensitiveViewsPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const file = {
  id: "view-1",
  at: "2026-12-24T04:30:00Z",
  personId: "staff-1",
  person: "Bo",
  pharmacyId: null,
  subjectId: "customer-1",
  subject: "Asha",
  kind: "rider_document",
  recordId: "rider-1",
  detail: "pan",
  reason: null,
  refused: false,
};
const refused = {
  ...file,
  id: "view-2",
  person: null,
  subject: null,
  kind: "patient",
  detail: null,
  reason: "Bank asked",
  refused: true,
};
const unknown = { ...refused, id: "view-3", subjectId: null, kind: "export", refused: false };

function show(rows: unknown[]) {
  const calls = serve(() => json({ rows, page: 1, size: 25, total: rows.length }));
  const page = openPage("/sensitive-views", { "/sensitive-views": <SensitiveViewsPage /> });
  return { ...page, last: () => new URL(`http://x${calls.at(-1)![0].slice(4)}`).searchParams };
}

const CUSTOMER = "0f8fad5b-d9cb-469f-a165-70867728950e";
const RIDER = "7c9e6679-7425-40de-944b-e07fc1f90ae7";

function open(lookup: () => Response | Promise<Response>, rows: unknown[] = []) {
  const calls = serve((url) =>
    url.pathname.endsWith("/subject")
      ? lookup()
      : json({ rows, page: 1, size: 25, total: rows.length }),
  );
  const page = openPage("/sensitive-views", { "/sensitive-views": <SensitiveViewsPage /> });
  return { calls, page };
}

function search(label: string, value: string) {
  const input = screen.getByLabelText<HTMLInputElement>(label);
  fireEvent.change(input, { target: { value } });
  fireEvent.submit(input.form!);
}

describe("SensitiveViewsPage", () => {
  // 02 AC-5
  it("shows who opened what, about whom and when", async () => {
    show([file, refused, unknown]);
    const link = await screen.findByRole("link", { name: "Rider document" });
    expect(link.getAttribute("href")).toBe("/riders/customer-1");
    const row = within(link.closest("tr")!);
    for (const text of ["PAN", "Bo", "Asha", "24 Dec 2026, 10:00 am"]) {
      expect(row.getByText(text)).toBeTruthy();
    }
    const second = within(screen.getByRole("rowheader", { name: "Patient record" }).closest("tr")!);
    expect(second.getByText("Refused")).toBeTruthy();
    expect(second.getAllByText("No name")).toHaveLength(2);
    expect(second.getByText("Bank asked")).toBeTruthy();
    const third = within(screen.getByRole("rowheader", { name: "Export" }).closest("tr")!);
    expect(third.getByText("—")).toBeTruthy();
  });

  it("searches by the person who looked and by the one concerned", async () => {
    const page = show([]);
    expect(await screen.findByText("No views in the last 30 days")).toBeTruthy();
    search("About", CUSTOMER);
    search("Seen by", "Bo");
    fireEvent.change(screen.getByLabelText("Opened"), { target: { value: "prescription" } });
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    expect(await screen.findByText("No views match these filters")).toBeTruthy();
    expect(Object.fromEntries(page.last())).toEqual({
      from: "2026-01-01",
      to: "2026-04-02",
      subject: CUSTOMER,
      person: "Bo",
      kind: "prescription",
      page: "1",
      size: "25",
    });
    fireEvent.click(screen.getAllByRole("button", { name: "Clear filters" })[0]!);
    expect(screen.getByLabelText<HTMLInputElement>("About").value).toBe("");
  });

  it("keeps a phone number out of every address", async () => {
    const { calls, page } = open(() => json({ accountIds: [CUSTOMER, RIDER] }));
    await screen.findByText("No views in the last 30 days");
    search("About", "98000 11122");
    await waitFor(() => expect(page.address()).toContain("subject="));
    const lookup = calls.find(([call]) => call.startsWith("POST"))!;
    expect(lookup[0]).toBe("POST /api/v1/admin/sensitive-views/subject");
    expect(JSON.stringify(lookup)).toContain("98000 11122");
    expect(decodeURIComponent(page.address())).toBe(
      `/sensitive-views?subject=${CUSTOMER},${RIDER}`,
    );
    expect(calls.map(([call]) => call).join()).not.toMatch(/98000|11122/);
    // The person still sees what they typed.
    expect(screen.getByLabelText<HTMLInputElement>("About").value).toBe("98000 11122");
  });

  it("shows an empty list, and no fault, for a number without an account", async () => {
    const { page } = open(() => json({ detail: "No account has this phone number." }, 404), [file]);
    await screen.findByText("Asha");
    search("About", "9800011133");
    expect(
      await screen.findByRole("heading", { name: "No account has this phone number." }),
    ).toBeTruthy();
    expect(screen.queryByText("Asha")).toBeNull();
    expect(screen.queryByText(/Nothing was changed/)).toBeNull();
    expect(screen.queryByRole("button", { name: "Try again" })).toBeNull();
    expect(page.address()).toBe("/sensitive-views");
    fireEvent.click(screen.getAllByRole("button", { name: "Clear filters" })[0]!);
    expect(await screen.findByText("Asha")).toBeTruthy();
  });

  it("keeps a phone number out of the address when it is typed as the person who looked", async () => {
    const { page } = open(() => json({ accountIds: [] }));
    await screen.findByText("No views in the last 30 days");
    search("Seen by", "(98765) 43210");
    expect(screen.getByRole("alert").textContent).toMatch(/cannot be searched here/);
    expect(page.address()).toBe("/sensitive-views");
  });

  it("asks for a whole number or id only after Enter", async () => {
    const { calls } = open(() => json({ accountIds: [] }));
    await screen.findByText("No views in the last 30 days");
    fireEvent.change(screen.getByLabelText("About"), { target: { value: "98000" } });
    await new Promise((done) => setTimeout(done, 450));
    expect(screen.queryByRole("alert")).toBeNull();
    search("About", "98000");
    expect(screen.getByRole("alert").textContent).toBe(
      "Type the full phone number or an account id.",
    );
    expect(calls.some(([call]) => call.startsWith("POST"))).toBe(false);
  });

  it("hides the person before after a failed search, and searches the same number again", async () => {
    const down = () => json({ detail: "Try later." }, 500);
    const answers = [() => json({ accountIds: [CUSTOMER] }), down, down, down];
    answers.push(() => json({ accountIds: [RIDER] }), down);
    const { calls, page } = open(() => answers.shift()!(), [file]);
    const lookups = () => calls.filter(([call]) => call.startsWith("POST")).length;
    await screen.findByText("Asha");
    search("About", "9800011122");
    await waitFor(() => expect(page.address()).toContain(CUSTOMER));
    await screen.findByText("Asha");

    search("About", "9800011133");
    expect((await screen.findByRole("alert")).textContent).toContain("Try later.");
    expect(screen.queryByText("Asha")).toBeNull();
    expect(screen.getByLabelText<HTMLInputElement>("About").value).toBe("9800011133");

    // Enter and the button both try the same number again.
    search("About", "9800011133");
    expect(screen.getByRole("button", { name: "Trying again" })).toBeTruthy();
    await waitFor(() => expect(lookups()).toBe(3));
    fireEvent.click(await screen.findByRole("button", { name: "Try again" }));
    await waitFor(() => expect(lookups()).toBe(4));
    search("About", "9800011133");
    await waitFor(() => expect(page.address()).toContain(RIDER));
    expect(await screen.findByText("Asha")).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();

    search("About", "9800011144");
    await screen.findByRole("alert");
    fireEvent.click(screen.getAllByRole("button", { name: "Clear filters" })[0]!);
    expect(await screen.findByText("Asha")).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
    expect(page.address()).toBe("/sensitive-views");
  });

  it("drops the answer of an older search", async () => {
    const answers: ((response: Response) => void)[] = [];
    const { page } = open(() => new Promise<Response>((done) => void answers.push(done)));
    await screen.findByText("No views in the last 30 days");
    search("About", "9800011144");
    search("About", "9800011155");
    search("About", CUSTOMER);
    await waitFor(() => expect(answers).toHaveLength(2));
    answers[0]!(json({ accountIds: [RIDER] }));
    answers[1]!(json({ detail: "No account has this phone number." }, 404));
    await new Promise((done) => setTimeout(done, 20));
    expect(page.address()).toBe(`/sensitive-views?subject=${CUSTOMER}`);
    expect(screen.queryByRole("alert")).toBeNull();
  });
});
