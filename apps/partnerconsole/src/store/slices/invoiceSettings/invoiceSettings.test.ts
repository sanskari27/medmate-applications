import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { invoiceSettingsReducer } from "./invoiceSettingsSlice";
import { loadInvoiceSettings, saveInvoiceSettings } from "./invoiceSettingsThunks";
const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "a",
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
function store() {
  const next = configureStore({
    reducer: { auth: authReducer, invoiceSettings: invoiceSettingsReducer },
  });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}
afterEach(() => vi.unstubAllGlobals());
describe("invoiceSettings slice", () => {
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ template: "classic" })),
    );
    const next = store();
    await next.dispatch(loadInvoiceSettings());
    expect(next.getState().invoiceSettings.settings.status).toBe("succeeded");
  });
  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(loadInvoiceSettings());
    expect(next.getState().invoiceSettings.settings.status).toBe("failed");
    expect(next.getState().invoiceSettings.settings.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
  it("keeps the saved logo on the loaded settings", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : new Request(input, init);
        if (request.method === "POST") {
          return json({
            template: "classic",
            accent: "#1B3D29",
            title: "TAX INVOICE",
            prefix: "CARE",
            signatory: "Owner",
            bankLine: "",
            showBank: false,
            terms: "",
            showLogo: true,
            showStamp: true,
            logo: "/pharmacies/1/documents/logo",
            signature: "/pharmacies/1/documents/signature",
            status: "approved",
            rejection: null,
            pinSetupRequired: false,
          });
        }
        return json({
          template: "classic",
          logo: null,
          signature: null,
          pharmacy: { name: "Care" },
        });
      }),
    );
    const next = store();
    await next.dispatch(saveInvoiceSettings(new FormData()));
    expect(next.getState().invoiceSettings.settings.data).toBeNull();
    await next.dispatch(loadInvoiceSettings());
    await next.dispatch(saveInvoiceSettings(new FormData()));
    expect(next.getState().invoiceSettings.settings.data?.logo).toEqual({
      contentType: "",
      url: "/pharmacies/1/documents/logo",
    });
  });
});
