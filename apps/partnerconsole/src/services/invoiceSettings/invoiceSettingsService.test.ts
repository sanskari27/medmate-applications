import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { readInvoiceSettings, updateInvoiceSettings } from "./invoiceSettingsService";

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

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function authed() {
  const store = configureStore({ reducer: { auth: authReducer } });
  store.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(store);
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("readInvoiceSettings", () => {
  it("returns the server payload", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ template: "classic" })),
    );
    await expect(readInvoiceSettings()).resolves.toEqual({
      template: "classic",
      logo: null,
      signature: null,
    });
  });

  it("turns stored logo and signature addresses into files", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          template: "classic",
          logo: "/pharmacies/1/documents/logo",
          signature: { contentType: "image/png", url: "/pharmacies/1/documents/signature" },
        }),
      ),
    );
    await expect(readInvoiceSettings()).resolves.toEqual({
      template: "classic",
      logo: { contentType: "", url: "/pharmacies/1/documents/logo" },
      signature: { contentType: "image/png", url: "/pharmacies/1/documents/signature" },
    });
  });

  it("drops a stored file that has no address", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ logo: { contentType: "image/png" }, signature: "" })),
    );
    await expect(updateInvoiceSettings(new FormData())).resolves.toEqual({
      logo: null,
      signature: null,
    });
  });

  it("throws the problem detail when the server rejects the call", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(readInvoiceSettings()).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});
