import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import type { Session } from "@/libs/types";
import type { PharmacyApplication } from "@/libs/utils/setupUtils/types";
import { SetupPage } from "./SetupPage";

const nameIsFile = vi.hoisted(() => ({ current: false }));

vi.mock("@/screens/setup/model/draft", async () => {
  const actual = await vi.importActual<typeof import("@/screens/setup/model/draft")>(
    "@/screens/setup/model/draft",
  );
  return {
    ...actual,
    applicationForm(draft: Parameters<typeof actual.applicationForm>[0]) {
      const body = actual.applicationForm(draft);
      if (nameIsFile.current) body.set("name", new File(["n"], "n.txt"));
      return body;
    },
  };
});

const application: PharmacyApplication = {
  pharmacyId: "pharmacy-id",
  status: "rejected",
  rejection: null,
  phone: "+919876543210",
  name: "Care Pharmacy",
  tagline: "Open late",
  email: "owner@example.com",
  address: "12 Market Road",
  city: "Bengaluru",
  state: "Karnataka",
  pincode: "560001",
  latitude: 12.9716,
  longitude: 77.5946,
  businessTypes: ["Retail Pharmacy"],
  industry: "Pharmacy & Healthcare",
  registrationType: "Proprietorship",
  pharmacyType: "pharmacy",
  gstin: "29ABCDE1234F1Z5",
  pan: "ABCDE1234F",
  drugLicenceNo: "DL-1",
  fssaiNo: "FSSAI-1",
  tradeLicenceNo: "TL-1",
  enableTds: false,
  enableTcs: false,
  pharmacistName: "Asha Rao",
  invoicePrefix: "CARE",
  terms: "Goods once sold",
  acceptOnlineOrders: true,
  selfOrderKiosk: false,
  eInvoicing: false,
  looseSelling: true,
  lowStockAlerts: true,
  submittedAt: "2026-11-11T10:00:00Z",
  documents: [
    { slot: "gst", contentType: "application/pdf", url: "/gst" },
    { slot: "pan", contentType: "image/png", url: "/pan" },
    { slot: "drug-licence", contentType: "image/png", url: "/drug" },
    { slot: "fssai", contentType: "image/png", url: "/fssai" },
    { slot: "trade-licence", contentType: "image/png", url: "/trade" },
    { slot: "pharmacist-certificate", contentType: "application/pdf", url: "/pharmacist" },
    { slot: "signature", contentType: "image/png", url: "/signature" },
  ],
};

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
    verificationStatus: "incomplete",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const saved = {
  pharmacyId: "pharmacy-id",
  status: "pending_compliance" as const,
  rejection: null,
  pinSetupRequired: false,
};

function json(body: unknown, status = 200) {
  return new Response(status === 204 ? null : JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(failSubmit = false) {
  writeSession(session);
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input instanceof Request ? input.url : input);
      const method = init?.method ?? "GET";
      if (url.includes("/auth/sign-out")) return json(null, 204);
      if (url.includes("/pharmacy/application") && method === "POST") {
        return failSubmit ? json({ detail: "nope" }, 400) : json(saved);
      }
      return json(application);
    }),
  );
  const store = createAppStore();
  render(
    <Provider store={store}>
      <SetupPage />
    </Provider>,
  );
  return store;
}

async function finish() {
  expect(await screen.findByRole("button", { name: "Get started" })).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Get started" }));
  for (let step = 0; step < 7; step += 1) {
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
  }
  fireEvent.click(screen.getByRole("button", { name: "Finish setup" }));
  fireEvent.click(screen.getAllByRole("button", { name: "Finish setup" })[1]);
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  nameIsFile.current = false;
});

describe("SetupPage", () => {
  it("renders nothing until there is a session", () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({})),
    );
    const view = render(
      <Provider store={createAppStore()}>
        <SetupPage />
      </Provider>,
    );
    expect(view.container.textContent).toBe("");
  });

  it("shows a load failure and signs out", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "down" }, 500)),
    );
    const store = createAppStore();
    render(
      <Provider store={store}>
        <SetupPage />
      </Provider>,
    );
    expect(await screen.findByText("Could not load the application")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    await waitFor(() => expect(store.getState().auth.session).toBeNull());
  });

  it("submits the application and keeps a file name off the display name", async () => {
    const store = renderPage();
    await finish();
    await waitFor(() =>
      expect(store.getState().auth.session?.account.verificationStatus).toBe("pending_compliance"),
    );
    expect(store.getState().auth.session?.account.displayName).toBe("Care Pharmacy");

    nameIsFile.current = true;
    cleanup();
    const fileStore = renderPage();
    await finish();
    await waitFor(() =>
      expect(fileStore.getState().auth.session?.account.verificationStatus).toBe(
        "pending_compliance",
      ),
    );
    expect(fileStore.getState().auth.session?.account.displayName).toBe("Ada");
  });

  it("shows the submit error from the server", async () => {
    renderPage(true);
    await finish();
    expect(await screen.findByText("nope")).toBeTruthy();
  });

  it("shows the loading shell while the application is in flight", async () => {
    writeSession(session);
    let release: (response: Response) => void = () => undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = resolve;
          }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <SetupPage />
      </Provider>,
    );
    expect(await screen.findByText("Loading your application")).toBeTruthy();
    release(json(application));
    expect(await screen.findByRole("button", { name: "Get started" })).toBeTruthy();
  });
});
