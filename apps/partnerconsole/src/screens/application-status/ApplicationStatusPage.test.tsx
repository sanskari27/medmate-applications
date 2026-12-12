import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { ApplicationStatusPage } from "./ApplicationStatusPage";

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
    verificationStatus: "pending_admin",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

describe("ApplicationStatusPage", () => {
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
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <ApplicationStatusPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByRole("progressbar", { name: "Application review" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
  });

  it("uses the signed-in review status", () => {
    writeSession(session);
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <ApplicationStatusPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByRole("progressbar", { name: "Application review" })).toBeTruthy();
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});
