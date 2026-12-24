import { act, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { sessionCleared } from "@/store/slices/auth";
import { LoginPage } from "./LoginPage";

describe("LoginPage", () => {
  it("renders", () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () =>
          new Response(JSON.stringify({ orders: [] }), {
            status: 200,
            headers: { "content-type": "application/json" },
          }),
      ),
    );
    const store = createAppStore();
    render(
      <Provider store={store}>
        <MemoryRouter>
          <LoginPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Get started")).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
    // Admin portal, task 6, fix round 1, web minor 11
    act(() => void store.dispatch(sessionCleared(true)));
    expect(screen.getByRole("alert").textContent).toMatch(
      /the server could not be told.+Close every other tab.+"Forgot PIN"/,
    );
  });
});
