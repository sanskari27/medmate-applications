import { act, cleanup, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it } from "vitest";
import { createAppStore } from "@/store";
import { sessionCleared } from "@/store/slices/auth";
import { LoginPage } from "./LoginPage";

afterEach(cleanup);

describe("LoginPage", () => {
  it("opens on the first onboarding slide", () => {
    const store = createAppStore();
    render(
      <Provider store={store}>
        <LoginPage />
      </Provider>,
    );
    expect(screen.getByRole("heading", { name: "Review pharmacy applications" })).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
    // fix round 1, web minor 11
    act(() => void store.dispatch(sessionCleared(true)));
    expect(screen.getByRole("alert").textContent).toMatch(
      /the server could not be told.+Close every other tab.+"End all sessions"/,
    );
  });
});
