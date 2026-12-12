import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { IconStore } from "@/components/atoms/Icon";
import { DashboardLayout } from "./DashboardLayout";

afterEach(() => {
  cleanup();
});

describe("DashboardLayout", () => {
  it("renders the signed-in name and the page", () => {
    render(
      <MemoryRouter initialEntries={["/dashboard"]}>
        <Routes>
          <Route
            element={
              <DashboardLayout
                items={[
                  {
                    path: "/dashboard",
                    label: "Pharmacies",
                    title: "Pharmacies",
                    sub: "Owners",
                    icon: <IconStore />,
                  },
                ]}
                displayName="Ada"
                roleLabel="Admin"
                onSignOut={() => {}}
              />
            }
          >
            <Route path="/dashboard" element={<p>Home</p>} />
          </Route>
        </Routes>
      </MemoryRouter>,
    );
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.getByText("Home")).toBeTruthy();
  });

  it("renders nothing when there is no navigation", () => {
    const view = render(
      <MemoryRouter>
        <DashboardLayout items={[]} displayName="Ada" roleLabel="Admin" onSignOut={() => {}} />
      </MemoryRouter>,
    );
    expect(view.container.textContent).toBe("");
  });

  it("opens the menu, navigates, and closes it", () => {
    const onSignOut = vi.fn();
    render(
      <MemoryRouter initialEntries={["/dashboard"]}>
        <Routes>
          <Route
            element={
              <DashboardLayout
                items={[
                  {
                    path: "/dashboard",
                    label: "Pharmacies",
                    title: "Pharmacies",
                    sub: "Owners",
                    icon: <IconStore />,
                  },
                  {
                    path: "/orders",
                    label: "Orders",
                    title: "Orders",
                    sub: "All",
                    icon: <IconStore />,
                  },
                ]}
                displayName="Ada"
                roleLabel="Admin"
                onSignOut={onSignOut}
              />
            }
          >
            <Route path="/dashboard" element={<p>Home</p>} />
            <Route path="/orders" element={<p>Orders page</p>} />
          </Route>
        </Routes>
      </MemoryRouter>,
    );
    fireEvent.click(screen.getByRole("button", { name: "Menu" }));
    expect(screen.getByRole("button", { name: "Close menu" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close menu" }));
    expect(screen.queryByRole("button", { name: "Close menu" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Orders" }));
    expect(screen.getByText("Orders page")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(onSignOut).toHaveBeenCalled();
  });
});
