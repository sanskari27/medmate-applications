import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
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
  afterEach(() => cleanup());

  it("collapses a group, signs out, and uses a fallback initial", () => {
    const onNavigate = vi.fn();
    const onSignOut = vi.fn();
    const view = render(
      <MemoryRouter>
        <Sidebar
          items={[home, { ...home, path: "/patients", label: "Patients" }, sales, more]}
          currentPath="/sales"
          open={false}
          rail={false}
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
          rail={false}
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

  it("keeps nav names in the icon rail", () => {
    render(
      <MemoryRouter>
        <Sidebar
          items={[home, sales]}
          currentPath="/dashboard"
          open={false}
          rail
          displayName="Ada"
          roleLabel="Owner"
          onNavigate={() => {}}
          onSignOut={() => {}}
        />
      </MemoryRouter>,
    );
    expect(screen.getByRole("link", { name: /Home/ })).toBeTruthy();
    expect(screen.getByRole("link", { name: /Sales/ })).toBeTruthy();
  });

  it("shows a waiting-order badge", () => {
    render(
      <MemoryRouter>
        <Sidebar
          items={[{ ...home, path: "/online-orders", label: "Online Orders", badge: 2 }]}
          currentPath="/dashboard"
          open={false}
          rail={false}
          displayName="Ada"
          roleLabel="Owner"
          onNavigate={() => {}}
          onSignOut={() => {}}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText("2")).toBeTruthy();
  });

  it("caps a waiting-order badge at 99+", () => {
    render(
      <MemoryRouter>
        <Sidebar
          items={[{ ...home, path: "/online-orders", label: "Online Orders", badge: 100 }]}
          currentPath="/dashboard"
          open={false}
          rail={false}
          displayName="Ada"
          roleLabel="Owner"
          onNavigate={() => {}}
          onSignOut={() => {}}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText("99+")).toBeTruthy();
  });
});
