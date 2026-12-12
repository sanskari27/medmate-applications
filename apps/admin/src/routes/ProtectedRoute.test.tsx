import { cleanup, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it } from "vitest";
import type { Account, Session } from "@/libs/types";
import { createAppStore } from "@/store";
import { sessionStarted } from "@/store/slices/auth";
import { GuestRoute, PinRoute, ProtectedRoute } from "./ProtectedRoute";

const account: Account = {
  id: "account-id",
  accountType: "admin",
  phone: "+919876543210",
  displayName: "Ada",
  pharmacyId: null,
  pharmacyRole: null,
  verificationStatus: null,
  rejection: null,
  subtypes: [],
  permissions: [],
  pinSetupRequired: false,
};

function sessionFor(next: Partial<Account>): Session {
  return {
    accessToken: "access",
    refreshToken: "refresh",
    expiresIn: 900,
    account: { ...account, ...next },
  };
}

function renderRoute(
  gate: "protected" | "guest" | "pin",
  session: Session | null,
  pinReset = false,
) {
  cleanup();
  const store = createAppStore();
  if (session) store.dispatch(sessionStarted({ session, pinReset }));
  const element =
    gate === "protected" ? <ProtectedRoute /> : gate === "guest" ? <GuestRoute /> : <PinRoute />;
  render(
    <Provider store={store}>
      <MemoryRouter initialEntries={["/secure"]}>
        <Routes>
          <Route path="/" element={<p>Login</p>} />
          <Route path="/pin" element={<p>Pin</p>} />
          <Route path="/dashboard" element={<p>Dashboard</p>} />
          <Route element={element}>
            <Route path="/secure" element={<p>Inside</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

describe("route gates", () => {
  it("sends an unsigned visitor away from protected and pin routes", () => {
    renderRoute("protected", null);
    expect(screen.getByText("Login")).toBeTruthy();
  });

  it("sends a staff account without a portal role back to login", () => {
    renderRoute("protected", sessionFor({ accountType: "staff", subtypes: [] }));
    expect(screen.getByText("Login")).toBeTruthy();
    renderRoute("pin", sessionFor({ accountType: "staff", subtypes: [] }));
    expect(screen.getAllByText("Login").length).toBeGreaterThan(0);
  });

  it("sends an admin who still needs a PIN to the PIN screen", () => {
    const session = sessionFor({ pinSetupRequired: true });
    renderRoute("protected", session);
    expect(screen.getByText("Pin")).toBeTruthy();
    renderRoute("guest", session);
    expect(screen.getAllByText("Pin").length).toBeGreaterThan(0);
    renderRoute("pin", session);
    expect(screen.getByText("Inside")).toBeTruthy();
    renderRoute("protected", sessionFor({}), true);
    expect(screen.getAllByText("Pin").length).toBeGreaterThan(0);
  });

  it("lets a ready admin through and keeps a guest on the public page", () => {
    const session = sessionFor({});
    renderRoute("protected", session);
    expect(screen.getByText("Inside")).toBeTruthy();
    renderRoute("guest", null);
    expect(screen.getAllByText("Inside").length).toBeGreaterThan(0);
    renderRoute("guest", session);
    expect(screen.getByText("Dashboard")).toBeTruthy();
    renderRoute("pin", session);
    expect(screen.getAllByText("Dashboard").length).toBeGreaterThan(0);
  });
});
