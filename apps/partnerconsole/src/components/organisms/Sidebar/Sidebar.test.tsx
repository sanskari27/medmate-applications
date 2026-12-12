import { fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { Sidebar } from "./Sidebar";
import type { NavEntry } from "./Sidebar.types";

const home: NavEntry = {
  path: "/dashboard",
  label: "Home",
  title: "Dashboard",
  sub: "Today",
  icon: <span>D</span>,
};

const sales: NavEntry = {
  path: "/sales",
  label: "Sales",
  title: "Sales",
  sub: "Bills",
  icon: <span>S</span>,
  group: "Store",
};

const more: NavEntry = {
  path: "/reports",
  label: "Reports",
  title: "Reports",
  sub: "Books",
  icon: <span>R</span>,
};

describe("Sidebar", () => {
  it("collapses a group, signs out, and uses a fallback initial", () => {
    const onNavigate = vi.fn();
    const onSignOut = vi.fn();
    const view = render(
      <MemoryRouter>
        <Sidebar
          items={[home, { ...home, path: "/patients", label: "Patients" }, sales, more]}
          currentPath="/sales"
          open={false}
          displayName="  "
          roleLabel="Owner"
          onNavigate={onNavigate}
          onSignOut={onSignOut}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText("P")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Collapse Store section" }));
    expect(screen.getByRole("button", { name: "Expand Store section" })).toBeTruthy();
    view.rerender(
      <MemoryRouter>
        <Sidebar
          items={[home, { ...home, path: "/patients", label: "Patients" }, sales, more]}
          currentPath="/reports"
          open
          displayName="Ada"
          roleLabel="Owner"
          onNavigate={onNavigate}
          onSignOut={onSignOut}
        />
      </MemoryRouter>,
    );
    expect(screen.getByRole("button", { name: "Collapse Store section" })).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: /Home/ }));
    expect(onNavigate).toHaveBeenCalledWith("/dashboard");
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(onSignOut).toHaveBeenCalledOnce();
  });
});
