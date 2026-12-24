import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { NoRightPage } from "./NoRightPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("NoRightPage", () => {
  // 01 AC-8
  it("names the role that has the right, after a failure and a second try", async () => {
    const answers = [
      new Response("{}", { status: 500 }),
      Response.json({
        roles: [{ key: "compliance", label: "Compliance" }],
        rights: [{ key: "applications:act", area: "Applications", roles: ["compliance"] }],
      }),
    ];
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => answers.shift()!),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <NoRightPage right="applications:act" />
        </MemoryRouter>
      </Provider>,
    );
    expect(
      screen.getByRole("heading", { level: 1, name: "Your role cannot open this page" }),
    ).toBeTruthy();
    expect(screen.getAllByRole("heading")).toHaveLength(1);
    expect(screen.getByText("Looking up the roles that can open it")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open the role guide" })).toBeTruthy();
    fireEvent.click(await screen.findByRole("button", { name: "Try again" }));
    expect(await screen.findByText(/This page is for Compliance\./)).toBeTruthy();
  });
});
