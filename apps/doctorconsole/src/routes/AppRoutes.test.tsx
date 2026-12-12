import { fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/services/auth/authTypes";
import { createAppStore } from "@/store";
import { AppRoutes } from "./AppRoutes";

function session(pinConfigured: boolean): Session {
  return {
    accessToken: "access-1",
    tokenType: "Bearer",
    expiresIn: 180,
    refreshToken: "refresh-1",
    refreshExpiresIn: 1800,
    account: {
      id: "account-id",
      accountType: "user",
      role: "master",
      phone: "+919876543210",
      email: "ada@example.com",
      displayName: "Ada",
      masterId: "account-id",
      pinConfigured,
    },
  };
}

function renderRoutes(saved: Session | null) {
  render(
    <Provider store={createAppStore(saved)}>
      <AppRoutes />
    </Provider>,
  );
}

describe("AppRoutes", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("opens home from a saved session even when no PIN is configured", () => {
    renderRoutes(session(false));
    expect(screen.getByRole("button", { name: "Sign out" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Set a PIN" })).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Create your login PIN" })).toBeNull();
  });

  it("opens the intro when nobody is signed in", () => {
    renderRoutes(null);
    expect(screen.getByRole("heading", { name: "The clinic, on one screen." })).toBeTruthy();
  });

  it("opens signup from the intro", () => {
    renderRoutes(null);
    fireEvent.click(screen.getByRole("button", { name: /Open a practice/ }));
    expect(screen.getByRole("heading", { name: "Create your clinic" })).toBeTruthy();
  });

  it("opens the PIN form from home", () => {
    renderRoutes(session(false));
    fireEvent.click(screen.getByRole("button", { name: "Set a PIN" }));
    expect(screen.getByRole("heading", { name: "Create your login PIN" })).toBeTruthy();
  });

  it("returns to the intro after sign-out", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        throw new TypeError("Failed to fetch");
      }),
    );
    renderRoutes(session(true));
    fireEvent.click(screen.getByRole("button", { name: "Sign out" }));
    expect(await screen.findByRole("heading", { name: "The clinic, on one screen." })).toBeTruthy();
  });
});
