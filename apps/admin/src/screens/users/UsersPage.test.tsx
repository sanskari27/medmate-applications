import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { LOOK_EVERY } from "@/libs/hooks/useReloadAt/useReloadAt";
import { json, openPage, serve } from "../../../test-page";
import { UsersPage } from "./UsersPage";

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

const nia = {
  id: "staff-1",
  displayName: "Nia",
  phone: "••••••0001",
  accountType: "staff",
  roles: ["support", "finance"],
  state: "active",
  lastSignInAt: "2026-12-24T04:00:00Z",
  createdBy: "Ada",
  registration: null,
};
const om = {
  ...nia,
  id: "admin-1",
  displayName: "Om",
  accountType: "admin",
  roles: ["pharmacist"],
  state: "invited",
  lastSignInAt: null,
  createdBy: null,
  registration: { state: "ends_soon", validUntil: "2027-01-10" },
};
const listed = (rows: unknown[]) => json({ rows, page: 1, size: 25, total: rows.length });

function show(post: (path: string) => Response | undefined = () => undefined, role = "admin") {
  const calls = serve((url, request) =>
    request.method === "GET" ? listed([nia, om]) : post(url.pathname),
  );
  const page = openPage("/users", { "/users": <UsersPage /> }, role);
  return { ...page, calls };
}

const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

async function open(name: string) {
  press(name);
  await screen.findByRole("dialog");
}

function fill() {
  type("Name", "Ada");
  type("Mobile", "9811111112");
  type("Email address", "ada@shop.in");
}

describe("UsersPage", () => {
  // 01 AC-4
  it("lets compliance read the list and change nothing", async () => {
    show(undefined, "compliance");
    expect((await screen.findByRole("link", { name: "Nia" })).getAttribute("href")).toBe(
      "/users/staff-1",
    );
    expect(screen.getByText("Finance, Support")).toBeTruthy();
    expect(screen.getByText("Admin, Pharmacist")).toBeTruthy();
    expect(screen.getByText("Registration ends on 10 Jan 2027")).toBeTruthy();
    expect(screen.getByText("Never")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Add/ })).toBeNull();
  });

  it("filters by state and role", async () => {
    const { calls } = show();
    await screen.findByRole("link", { name: "Nia" });
    type("State", "disabled");
    type("Role", "admin");
    await waitFor(() =>
      expect(calls.at(-1)![0]).toBe("GET /staff?state=disabled&role=admin&page=1&size=25"),
    );
  });

  // fix round 1, web minor 3
  it("shows by itself when the first suspension is over", async () => {
    vi.useFakeTimers({ now: Date.parse("2026-12-24T04:00:00Z"), shouldAdvanceTime: true });
    const suspended = (id: string, suspendedUntil: string) => ({
      ...om,
      id,
      displayName: id,
      state: "suspended",
      suspendedUntil,
    });
    let rows: unknown[] = [
      suspended("late", "2026-12-24T09:00:00Z"),
      suspended("early", "2026-12-24T05:00:00Z"),
    ];
    serve(() => listed(rows));
    openPage("/users", { "/users": <UsersPage /> });
    await screen.findByRole("link", { name: "early" });
    expect(screen.getAllByText("Suspended", { selector: "td *" })).toHaveLength(2);
    rows = [rows[0], nia];
    await act(() => vi.advanceTimersByTimeAsync(3_600_000 + LOOK_EVERY));
    expect(await screen.findByRole("link", { name: "Nia" })).toBeTruthy();
  });

  // 01 ACC-2
  it("adds a person and opens the page of that person", async () => {
    const { calls, address } = show(() => json({ person: { id: "staff-9" } }, 201));
    await screen.findByRole("link", { name: "Nia" });
    await open("Add a person");
    press("Cancel");
    await open("Add a person");
    fill();
    fireEvent.click(screen.getByRole("checkbox", { name: "Sales" }));
    press("Add person");
    await waitFor(() => expect(address()).toBe("/users/staff-9"));
    expect(calls.find(([line]) => line === "POST /staff")![1]).toEqual({
      phone: "9811111112",
      displayName: "Ada",
      email: "ada@shop.in",
      subtypes: ["sales"],
    });
  });

  // 01 ACC-6
  it("sends a new admin for approval, and shows a refusal as it is", async () => {
    let refuse = true;
    const receipt = { id: "r", title: "Add an admin", expiresAt: "2026-12-27T04:00:00Z" };
    const { calls } = show(() =>
      refuse ? json({ detail: "This number has a MedMate account." }, 409) : json(receipt, 202),
    );
    await screen.findByRole("link", { name: "Nia" });
    await open("Add an admin");
    fill();
    type("Reason", "Second founder");
    press("Ask to add admin");
    expect(await screen.findByText("This number has a MedMate account.")).toBeTruthy();
    refuse = false;
    press("Ask to add admin");
    expect(await screen.findByText(/"Add an admin" was sent for approval/)).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(calls.at(-1)).toEqual([
      "POST /staff/admins",
      {
        phone: "9811111112",
        displayName: "Ada",
        email: "ada@shop.in",
        reason: "Second founder",
      },
    ]);
  });
});
