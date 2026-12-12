import { fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { DashboardLayout } from "./DashboardLayout";

const item = {
  path: "/dashboard",
  label: "Home",
  title: "Dashboard",
  sub: "Today",
  icon: <span>D</span>,
};

describe("DashboardLayout", () => {
  it("opens the menu and renders nothing without nav", () => {
    const onSignOut = vi.fn();
    const view = render(
      <MemoryRouter initialEntries={["/missing"]}>
        <Routes>
          <Route
            element={
              <DashboardLayout
                items={[{ ...item, title: "" }]}
                displayName="Ada"
                roleLabel="Owner"
                onSignOut={onSignOut}
              />
            }
          >
            <Route path="*" element={<p>Child</p>} />
          </Route>
        </Routes>
      </MemoryRouter>,
    );
    expect(screen.getByText("Child")).toBeTruthy();
    expect(screen.queryByRole("heading")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Menu" }));
    fireEvent.click(screen.getByRole("button", { name: "Close menu" }));
    fireEvent.click(screen.getByRole("link", { name: /Home/ }));
    expect(screen.queryByRole("button", { name: "Close menu" })).toBeNull();

    view.rerender(
      <MemoryRouter initialEntries={["/dashboard"]}>
        <DashboardLayout items={[]} displayName="Ada" roleLabel="Owner" onSignOut={onSignOut} />
      </MemoryRouter>,
    );
    expect(screen.queryByRole("heading")).toBeNull();
    expect(screen.queryByText("Child")).toBeNull();
  });
});
