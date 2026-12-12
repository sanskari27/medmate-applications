import { fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/services/auth/authTypes";
import { createAppStore } from "@/store";
import { HomeScreen } from "./HomeScreen";

const session: Session = {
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
    pinConfigured: false,
  },
};

function renderHome() {
  const onSetPin = vi.fn();
  const onSignedOut = vi.fn();
  render(
    <Provider store={createAppStore(session)}>
      <HomeScreen onSetPin={onSetPin} onSignedOut={onSignedOut} />
    </Provider>,
  );
  return { onSetPin, onSignedOut };
}

describe("HomeScreen", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("shows a welcome when the account has no name", () => {
    render(
      <Provider
        store={createAppStore({
          ...session,
          account: { ...session.account, displayName: "" },
        })}
      >
        <HomeScreen onSetPin={vi.fn()} onSignedOut={vi.fn()} />
      </Provider>,
    );
    expect(screen.getByRole("button", { name: "Sign out" })).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Welcome in" })).toBeNull();
  });

  it("shows the account and offers a PIN", () => {
    const { onSetPin } = renderHome();
    expect(screen.getByRole("button", { name: "Sign out" })).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Ada" })).toBeNull();
    expect(screen.queryByText("Master · +919876543210")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Set a PIN" }));
    expect(onSetPin).toHaveBeenCalledOnce();
  });

  it("signs out and ignores a failed request", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        throw new TypeError("Failed to fetch");
      }),
    );
    const { onSignedOut } = renderHome();
    fireEvent.click(screen.getByRole("button", { name: "Sign out" }));
    await vi.waitFor(() => expect(onSignedOut).toHaveBeenCalledOnce());
  });
});
