import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { signInAs } from "../../../test-rights";
import { RoleGuidePage } from "./RoleGuidePage";

const guide = {
  roles: [
    { key: "finance", label: "Finance" },
    { key: "admin", label: "Admin" },
  ],
  rights: [
    { key: "payouts:read", area: "Payouts", roles: ["finance", "admin"] },
    { key: "staff:act", area: "Staff", roles: ["admin"] },
  ],
};

function renderPage(...answers: Response[]) {
  const fetchMock = vi.fn(async (_input: Request) => answers.shift()!);
  vi.stubGlobal("fetch", fetchMock);
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <RoleGuidePage />
      </MemoryRouter>
    </Provider>,
  );
  return fetchMock;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("RoleGuidePage", () => {
  // 01 ACC-1
  it("shows what each role can do and marks the role of the reader", async () => {
    signInAs("finance");
    const fetchMock = renderPage(Response.json(guide));
    expect(screen.getByText("Loading the role guide")).toBeTruthy();
    expect(await screen.findByRole("columnheader", { name: "Finance (you)" })).toBeTruthy();
    expect(screen.getByRole("columnheader", { name: "Admin" })).toBeTruthy();
    expect(screen.getByRole("rowheader", { name: "Staff" })).toBeTruthy();
    expect(screen.getByRole("table", { name: "Rights by area and role" })).toBeTruthy();
    const staff = within(screen.getByText("Staff").closest("tr")!);
    expect(staff.getByText("No access")).toBeTruthy();
    expect(staff.getByText("Act")).toBeTruthy();
    expect(fetchMock.mock.calls[0]![0].url).toContain("/staff/role-guide");
  });

  it("marks the admin column for an admin", async () => {
    signInAs("admin");
    renderPage(Response.json(guide));
    expect(await screen.findByRole("columnheader", { name: "Admin (you)" })).toBeTruthy();
  });

  it("reports a failure, tries again, and shows an empty list", async () => {
    renderPage(new Response("{}", { status: 500 }), Response.json({ roles: [], rights: [] }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("No roles yet")).toBeTruthy();
  });
});
