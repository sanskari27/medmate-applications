import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { hospitalsReducer } from "./hospitalsSlice";
import {
  selectHospitalDetail,
  selectHospitalRows,
  selectHospitalSave,
  selectHospitals,
} from "./hospitalsSelectors";
import {
  loadHospitals,
  readHospitalDetail,
  repayHospitalRequest,
  saveHospitalRequest,
} from "./hospitalsThunks";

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

const row = {
  id: "h1",
  name: "City Hospital",
  phone: "9886012345",
  contactName: "Neel",
  outstanding: "0.00",
  advance: "0.00",
};

const detail = { hospital: row, transactions: [] };

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function store() {
  const next = configureStore({ reducer: { auth: authReducer, hospitals: hospitalsReducer } });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}

afterEach(() => vi.unstubAllGlobals());

describe("hospitals slice", () => {
  it("loads, saves, and settles a hospital", async () => {
    let listFails = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/repayments")) return json({ repayment: { code: "HR-001" } }, 201);
        if (method === "POST" || method === "PATCH") return json({ hospital: row }, 201);
        if (url.includes("/pharmacy/hospitals/h1")) return json(detail);
        if (listFails) return json({ detail: "Hospitals down" }, 500);
        return json({ hospitals: [row] });
      }),
    );
    const next = store();
    expect(selectHospitalRows(next.getState())).toEqual([]);
    await next.dispatch(loadHospitals("city"));
    expect(selectHospitals(next.getState()).status).toBe("succeeded");
    expect(selectHospitalRows(next.getState())).toEqual([row]);
    listFails = true;
    await next.dispatch(
      saveHospitalRequest({
        body: { name: "City", phone: "9886012345", contactName: "Neel", gstin: "" },
      }),
    );
    expect(selectHospitalSave(next.getState()).status).toBe("succeeded");
    expect(selectHospitalRows(next.getState())).toEqual([row]);
    listFails = false;
    await next.dispatch(
      saveHospitalRequest({
        id: "h1",
        body: { name: "City", phone: "9886012345", contactName: "Neel", gstin: "" },
      }),
    );
    expect(next.getState().hospitals.list.data).toEqual({ hospitals: [row] });
    await next.dispatch(
      repayHospitalRequest({ id: "h1", amount: "10.00", mode: "upi", note: "paid", key: "k" }),
    );
    expect(selectHospitalDetail(next.getState()).data).toEqual(detail);
  });

  it("records a rejected load, save, detail, and repayment", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Hospitals down" }, 400)),
    );
    const next = store();
    await next.dispatch(loadHospitals(""));
    expect(next.getState().hospitals.list.error).toBe("Hospitals down");
    await next.dispatch(
      saveHospitalRequest({
        body: { name: "City", phone: "9886012345", contactName: "Neel", gstin: "" },
      }),
    );
    expect(selectHospitalSave(next.getState()).error).toBe("Hospitals down");
    await next.dispatch(readHospitalDetail("h1"));
    expect(selectHospitalDetail(next.getState()).error).toBe("Hospitals down");
    await next.dispatch(
      repayHospitalRequest({ id: "h1", amount: "10.00", mode: "card", key: "k" }),
    );
    expect(selectHospitalSave(next.getState()).error).toBe("Hospitals down");
  });
});
