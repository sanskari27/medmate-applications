import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { IconStore } from "@/components/atoms/Icon";
import { Sidebar } from "./Sidebar";

afterEach(() => {
  cleanup();
});

describe("Sidebar", () => {
  it("renders the signed-in name", () => {
    render(
      <Sidebar
        items={[
          {
            path: "/pharmacies",
            label: "Pharmacies",
            title: "Pharmacies",
            sub: "Owners",
            icon: <IconStore />,
          },
        ]}
        currentPath="/pharmacies"
        open
        displayName="Ada"
        roleLabel="Admin"
        onNavigate={() => {}}
        onSignOut={() => {}}
      />,
    );
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.getByText("Admin Console")).toBeTruthy();
  });

  it("navigates, groups a section, and uses a placeholder initial", () => {
    const onNavigate = vi.fn();
    const onSignOut = vi.fn();
    render(
      <Sidebar
        items={[
          {
            path: "/pharmacies",
            label: "Pharmacies",
            title: "Pharmacies",
            sub: "Owners",
            icon: <IconStore />,
            group: "Work",
          },
          {
            path: "/orders",
            label: "Orders",
            title: "Orders",
            sub: "All",
            icon: <IconStore />,
            group: "Work",
          },
        ]}
        currentPath="/elsewhere"
        open={false}
        displayName="  "
        roleLabel=""
        onNavigate={onNavigate}
        onSignOut={onSignOut}
      />,
    );
    expect(screen.getByText("Work")).toBeTruthy();
    expect(screen.getByText("P")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Orders" }));
    expect(onNavigate).toHaveBeenCalledWith("/orders");
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(onSignOut).toHaveBeenCalled();
  });
});
