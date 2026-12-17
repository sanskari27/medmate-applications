import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

beforeEach(() => {
  sessionStorage.clear();
});

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

describe("main", () => {
  it("renders the app and persists auth changes", async () => {
    document.body.innerHTML = '<div id="root"></div>';
    vi.resetModules();
    await import("./main");
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () =>
          new Response(JSON.stringify({ success: true, data: { orders: [] } }), {
            status: 200,
            headers: { "content-type": "application/json" },
          }),
      ),
    );
    const { store } = await import("./store");
    const { sessionCleared, sessionStarted } = await import("./store/slices/auth/authSlice");
    store.dispatch(sessionStarted({ session, pinReset: true }));
    expect(sessionStorage.getItem("medmate.dispensary.session")).toContain("access");
    store.dispatch(sessionCleared());
    expect(sessionStorage.getItem("medmate.dispensary.session")).toBeNull();
  }, 20_000);

  it("throws when the root element is missing", async () => {
    document.body.innerHTML = "";
    vi.resetModules();
    await expect(import("./main")).rejects.toThrow("root missing");
  });
});
