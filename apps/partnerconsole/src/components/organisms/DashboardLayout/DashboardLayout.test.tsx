import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { usePageChrome } from "../PageChrome/PageChromeContext";
import { DashboardLayout } from "./DashboardLayout";

const item = {
  path: "/dashboard",
  label: "Home",
  title: "Dashboard",
  sub: "Today",
  icon: <span>D</span>,
};

function Detail() {
  usePageChrome("Order 12", "Online order detail");
  return <p>Detail</p>;
}

describe("DashboardLayout", () => {
  afterEach(() => cleanup());

  it("opens the menu and renders nothing without nav", () => {
    const onSignOut = vi.fn();
    const view = render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/missing"]}>
          <Routes>
            <Route
              element={
                <DashboardLayout
                  items={[item]}
                  displayName="Ada"
                  roleLabel="Owner"
                  onSignOut={onSignOut}
                />
              }
            >
              <Route path="*" element={<p>Child</p>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Child")).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Dashboard" })).toBeTruthy();
    expect(screen.getByText("Today")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Export CSV" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Menu" }));
    fireEvent.click(screen.getByRole("button", { name: "Close menu" }));
    fireEvent.click(screen.getByRole("link", { name: /Home/ }));
    expect(screen.queryByRole("button", { name: "Close menu" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Collapse sidebar" }));
    expect(document.querySelector("[data-slot=app-sidebar]")?.className).toContain(
      "min-[1100px]:w-[74px]",
    );

    view.rerender(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/dashboard"]}>
          <DashboardLayout items={[]} displayName="Ada" roleLabel="Owner" onSignOut={onSignOut} />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.queryByRole("heading")).toBeNull();
    expect(screen.queryByText("Child")).toBeNull();
    fireEvent.pointerDown(window);
    fireEvent.keyDown(window, { key: "a" });
  });

  it("replaces the bar title from the open screen", async () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/online-orders/12"]}>
          <Routes>
            <Route
              element={
                <DashboardLayout
                  items={[{ ...item, path: "/online-orders" }]}
                  displayName="Ada"
                  roleLabel="Owner"
                  onSignOut={() => {}}
                />
              }
            >
              <Route path="/online-orders/:orderId" element={<Detail />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("heading", { name: "Order 12" })).toBeTruthy();
    expect(screen.getByText("Online order detail")).toBeTruthy();
  });
});
