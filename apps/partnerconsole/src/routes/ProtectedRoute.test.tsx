import type { JSX } from "react";
import { cleanup, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import type { Session } from "@/libs/types";
import {
  GuestRoute,
  PinRoute,
  ProtectedRoute,
  RestrictedRoute,
  SetupRoute,
  StatusRoute,
} from "./ProtectedRoute";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function renderRoute(Gate: () => JSX.Element, path: string, account: Session["account"] | null) {
  sessionStorage.clear();
  if (account) writeSession({ ...session, account });
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route element={<Gate />}>
            <Route path={path} element={<p>Inside</p>} />
          </Route>
          <Route path="*" element={<p>Outside</p>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  sessionStorage.clear();
});

describe("route gates", () => {
  it("keeps each gate only on its own home path", () => {
    const approved = session.account;
    const cases: [() => JSX.Element, string, Session["account"] | null, boolean][] = [
      [ProtectedRoute, "/dashboard", approved, true],
      [ProtectedRoute, "/dashboard", null, false],
      [GuestRoute, "/", null, true],
      [GuestRoute, "/", approved, false],
      [PinRoute, "/pin", { ...approved, pinSetupRequired: true }, true],
      [PinRoute, "/pin", approved, false],
      [SetupRoute, "/setup", { ...approved, verificationStatus: "incomplete" }, true],
      [SetupRoute, "/setup", { ...approved, verificationStatus: "rejected" }, true],
      [SetupRoute, "/setup", approved, false],
      [
        StatusRoute,
        "/application-status",
        { ...approved, verificationStatus: "pending_compliance" },
        true,
      ],
      [
        StatusRoute,
        "/application-status",
        { ...approved, verificationStatus: "pending_admin" },
        true,
      ],
      [StatusRoute, "/application-status", approved, false],
      [RestrictedRoute, "/account-restricted", { ...approved, disabled: true }, true],
      [RestrictedRoute, "/account-restricted", { ...approved, pharmacyRole: "staff" }, false],
    ];
    for (const [Gate, path, account, inside] of cases) {
      cleanup();
      renderRoute(Gate, path, account);
      expect(screen.getByText(inside ? "Inside" : "Outside")).toBeTruthy();
    }
  });
});
