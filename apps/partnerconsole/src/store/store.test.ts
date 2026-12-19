import { afterEach, describe, expect, it, vi } from "vitest";
import { request } from "@/services/http";
import { persistBillingDraft, writeSession } from "@/services/storage";
import { initialBillingState } from "./slices/billing/billingSlice";
import { createAppStore } from "./store";
import type { Session } from "@/libs/types";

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

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
  localStorage.clear();
});

describe("createAppStore", () => {
  it("dispatches a cleared session through the injected store", async () => {
    const app = createAppStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify({ title: "Unauthorized" }), { status: 401 })),
    );
    await expect(request("/ping")).rejects.toMatchObject({ status: 401 });
    expect(app.getState().auth.session).toBeNull();
  });

  it("restores an in-progress sale for the signed-in account", () => {
    writeSession(session);
    persistBillingDraft(session.account.id, {
      ...initialBillingState,
      patientName: "Ada",
      lines: [
        {
          key: "med-a",
          productId: "med-a",
          batchNo: "B1",
          qty: 1,
          discountType: "none",
          discountValue: 0,
        },
      ],
    });
    const app = createAppStore();
    expect(app.getState().billing.patientName).toBe("Ada");
    expect(app.getState().billing.lines).toHaveLength(1);
  });
});
