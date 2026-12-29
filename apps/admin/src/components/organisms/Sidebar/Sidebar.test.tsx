import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { Sidebar } from "./Sidebar";
import type { SidebarProps } from "./Sidebar.types";

afterEach(cleanup);

function show(props: Partial<SidebarProps> = {}) {
  const onSignOut = vi.fn();
  render(
    <MemoryRouter>
      <Sidebar
        items={[
          { path: "/orders", label: "All orders", group: "Orders" },
          { path: "/orders?status=STUCK", label: "Stuck", group: "Orders", queue: "stuckOrders" },
          { path: "/reviews", label: "Applications", group: "Pharmacies", queue: "applications" },
          { path: "/leads", label: "Leads", group: "Growth and support", queue: "leads" },
          { path: "/support", label: "Cases", group: "Growth and support", queue: "cases" },
          { path: "/team-chat", label: "Team Chat", group: "Today", badge: 3 },
        ]}
        current="/orders?status=STUCK"
        counts={{ stuckOrders: 2, applications: 0, leads: null }}
        open
        displayName="Ada"
        roleLabel="Admin"
        onSignOut={onSignOut}
        {...props}
      />
    </MemoryRouter>,
  );
  return onSignOut;
}

describe("Sidebar", () => {
  it("shows real links in the groups of the plan, and no empty group", () => {
    show();
    const nav = within(screen.getByRole("navigation", { name: "Main" }));
    expect(nav.getAllByRole("group").map((g) => g.firstElementChild!.textContent)).toEqual([
      "Today",
      "Orders",
      "Pharmacies",
      "Growth and support",
    ]);
    expect(nav.getByRole("link", { name: "All orders" }).getAttribute("href")).toBe("/orders");
    expect(nav.getByRole("link", { name: /^Stuck/ }).getAttribute("aria-current")).toBe("page");
  });

  // 04: "If a count service fails, the queue page still opens and the count shows a dash."
  it("shows the number of open items, and a dash when it is not known", () => {
    show();
    expect(screen.getByRole("link", { name: /Stuck.*, 2 waiting/ })).toBeTruthy();
    expect(screen.getByRole("link", { name: /Applications.*, 0 waiting/ })).toBeTruthy();
    const leads = screen.getByRole("link", { name: /Leads.*, count not known/ });
    expect(leads.textContent).toContain("–");
    expect(leads.getAttribute("href")).toBe("/leads");
    expect(screen.getByRole("link", { name: "Cases" })).toBeTruthy();
    expect(screen.getByRole("link", { name: /Team Chat.*, 3 waiting/ })).toBeTruthy();
  });

  it("opens the own account from the name", () => {
    show();
    expect(
      screen.getByRole("link", { name: /^Your account:\s*Ada\s*,\s*Admin$/ }).getAttribute("href"),
    ).toBe("/account");
  });

  it("signs out, and uses a placeholder initial", () => {
    const onSignOut = show({ displayName: "  ", roleLabel: "", open: false });
    expect(screen.getByText("P")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(onSignOut).toHaveBeenCalled();
  });
});
