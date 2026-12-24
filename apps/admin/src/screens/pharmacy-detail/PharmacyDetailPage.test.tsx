import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Account, Session } from "@/libs/types";
import { PharmacyDetailPage } from "./PharmacyDetailPage";
import { rightsOf } from "../../../test-rights";
import { reasonCodes } from "../../../test-page";

const staffAccount: Account = {
  id: "account-id",
  accountType: "staff",
  phone: "+919876543210",
  displayName: "Sam",
  pharmacyId: null,
  pharmacyRole: null,
  verificationStatus: null,
  rejection: null,
  subtypes: ["compliance"],
  permissions: [],
  rights: rightsOf("compliance"),
  pinSetupRequired: false,
};

const adminAccount: Account = {
  ...staffAccount,
  accountType: "admin",
  subtypes: [],
  rights: rightsOf("admin"),
  displayName: "Ada",
};

function owner(overrides: Record<string, unknown> = {}) {
  return {
    pharmacyId: "pharm-1",
    status: "approved",
    rejection: null,
    phone: "+919876543210",
    name: "Care Pharmacy",
    tagline: null,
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
    gstin: "•••• F1Z5",
    pan: "•••• 234F",
    drugLicenceNo: "DL-1",
    fssaiNo: "FSSAI-1",
    tradeLicenceNo: "TL-1",
    enableTds: false,
    enableTcs: false,
    pharmacistName: "A. Rao",
    invoicePrefix: "CARE",
    terms: null,
    acceptOnlineOrders: true,
    selfOrderKiosk: false,
    eInvoicing: false,
    looseSelling: true,
    lowStockAlerts: true,
    submittedAt: "2026-11-11T10:00:00Z",
    documents: [],
    blockState: "clear",
    request: null,
    ...overrides,
  };
}

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderDetail(account: Account, body: unknown, next: unknown = body, entry = "") {
  const session: Session = {
    accessToken: "access",
    refreshToken: "refresh",
    expiresIn: 900,
    account,
  };
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  const posts: { url: string; body: string }[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo) => {
      const url = requestUrl(input);
      const method = input instanceof Request ? input.method : "GET";
      if (method === "POST" && input instanceof Request) {
        posts.push({ url, body: await input.text() });
        return json(next);
      }
      if (url.includes("/files/gst")) {
        const headers = input instanceof Request ? input.headers : new Headers();
        expect(headers.get("authorization")).toBe("Bearer access");
        return new Response(new Uint8Array([1]), {
          headers: { "content-type": "application/pdf" },
        });
      }
      if (url.includes("/files/")) return json({ detail: "Document was not found" }, 404);
      if (url.includes("/reason-codes")) return json(reasonCodes);
      if (url.includes("/pharmacy-owners/pharm-1")) return json(body);
      return json({ detail: "Not found" }, 404);
    }),
  );
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[`/pharmacies/pharm-1${entry}`]}>
        <Routes>
          <Route path="/pharmacies/:pharmacyId" element={<PharmacyDetailPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
  return posts;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("PharmacyDetailPage", () => {
  // 01 AC-3
  it("shows support a pharmacy without tax numbers, documents or sales", async () => {
    renderDetail(
      { ...staffAccount, subtypes: ["support"], rights: rightsOf("support") },
      owner({ gstin: null, pan: null, enableTds: null, enableTcs: null, documents: [] }),
    );
    expect(await screen.findByText("pharm-1")).toBeTruthy();
    expect(screen.queryByText("Licences")).toBeNull();
    expect(screen.queryByText("GSTIN")).toBeNull();
    expect(screen.queryByText("Missing documents")).toBeNull();
    expect(screen.queryByRole("link", { name: "Documents" })).toBeNull();
    expect(screen.queryByRole("link", { name: "Activity" })).toBeNull();
    expect(screen.queryByRole("link", { name: "Open payouts" })).toBeNull();
    expect(screen.queryByRole("button", { name: "PAN card" })).toBeNull();
    expect(screen.queryByRole("button", { name: /block/i })).toBeNull();
    const paths = vi.mocked(fetch).mock.calls.map(([input]) => requestUrl(input));
    expect(paths.some((path) => path.includes("pharmacy-insights"))).toBe(false);
  });

  it("shows the stored rejection, extra details, and request time", async () => {
    renderDetail(
      adminAccount,
      owner({
        status: "rejected",
        rejection: { stage: "compliance", comment: "Licence is unreadable" },
        createdAt: "2026-11-01T10:00:00Z",
        extraDetails: [{ label: "Website", value: "care.example" }],
        reviews: [],
        blockHistory: [],
        blockState: "requested",
        request: { id: "req-1", reason: "Missing licence", requestedAt: "2026-11-12T10:00:00Z" },
      }),
    );
    expect(await screen.findByText("pharm-1")).toBeTruthy();
    expect(screen.getByText("Compliance · Licence is unreadable")).toBeTruthy();
    expect(screen.getByText("Website")).toBeTruthy();
    expect(screen.getByText("care.example")).toBeTruthy();
    const times = [...document.querySelectorAll("time")].map((node) =>
      node.getAttribute("datetime"),
    );
    expect(times).toContain("2026-11-12T10:00:00Z");
    expect(screen.getByText("No review decisions.")).toBeTruthy();
    expect(screen.getByText("No closed block requests.")).toBeTruthy();
  });

  it("opens a pharmacy whose owner payload omitted business types", async () => {
    const sparse = owner();
    delete (sparse as { businessTypes?: string[] }).businessTypes;
    renderDetail(adminAccount, sparse);
    expect(await screen.findByRole("heading", { name: "Care Pharmacy" })).toBeTruthy();
    expect(screen.getByText("Business types")).toBeTruthy();
  });

  it("lets staff request a block and refuses an empty reason", async () => {
    const posts = renderDetail(
      staffAccount,
      owner(),
      owner({
        blockState: "requested",
        request: { id: "req-1", reason: "Missing licence", requestedAt: "2026-11-12T10:00:00Z" },
      }),
    );
    fireEvent.click(await screen.findByRole("button", { name: "Ask to block" }));
    expect(screen.queryByRole("button", { name: "Block pharmacy" })).toBeNull();
    const dialog = await screen.findByRole("dialog", { name: "Ask to block Care Pharmacy?" });
    const note = within(dialog).getByRole("textbox", { name: "Note" });
    expect(note.getAttribute("maxlength")).toBe("500");
    fireEvent.click(within(dialog).getByRole("button", { name: "Ask to block" }));
    expect(within(dialog).getByRole("alert").textContent).toBe("Choose a reason first.");
    expect(posts).toHaveLength(0);
    fireEvent.click(within(dialog).getByRole("button", { name: "Go back" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Ask to block" }));
    await screen.findByRole("option", { name: "Other" });
    fireEvent.change(screen.getByRole("combobox", { name: "Reason" }), {
      target: { value: "other" },
    });
    fireEvent.change(await screen.findByRole("textbox", { name: "Note" }), {
      target: { value: "  Missing licence  " },
    });
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Ask to block" }),
    );
    expect(await screen.findByText("Waiting for admin review.")).toBeTruthy();
    expect(posts).toHaveLength(1);
    expect(posts[0]?.url).toContain("/pharmacy-owners/pharm-1/block-requests");
    expect(JSON.parse(posts[0]?.body ?? "{}")).toEqual({
      reasonCode: "other",
      note: "Missing licence",
    });
    expect(screen.getAllByText("Block requested")).toHaveLength(2);
    expect(screen.getByText("The block request is sent to an admin.")).toBeTruthy();
  });

  it("lets platform admin approve a request", async () => {
    const posts = renderDetail(
      adminAccount,
      owner({
        blockState: "requested",
        request: { id: "req-1", reason: "Missing licence", requestedAt: "2026-11-12T10:00:00Z" },
      }),
      owner({ blockState: "blocked", request: null }),
    );
    expect(await screen.findByText("Missing licence")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Ask to block" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Block pharmacy" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Approve block" }));
    fireEvent.click(
      within(
        await screen.findByRole("dialog", { name: "Approve the block of Care Pharmacy?" }),
      ).getByRole("button", { name: "Approve block" }),
    );
    expect(await screen.findByRole("button", { name: "Unblock pharmacy" })).toBeTruthy();
    expect(posts[0]?.url).toContain("/block-requests/req-1/decision");
    expect(JSON.parse(posts[0]?.body ?? "{}")).toEqual({ decision: "approve" });
    expect(screen.getByText("Blocked")).toBeTruthy();
  });

  it("lets platform admin block directly", async () => {
    const posts = renderDetail(
      adminAccount,
      owner(),
      owner({ blockState: "blocked", request: null }),
    );
    fireEvent.click(await screen.findByRole("button", { name: "Block pharmacy" }));
    expect(posts).toHaveLength(0);
    const dialog = within(await screen.findByRole("dialog", { name: "Block Care Pharmacy?" }));
    fireEvent.click(dialog.getByRole("button", { name: "Block pharmacy" }));
    expect(dialog.getByText("Choose a reason first.")).toBeTruthy();
    await dialog.findByRole("option", { name: "Suspected fraud" });
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "fraud" } });
    fireEvent.change(dialog.getByLabelText("Note"), { target: { value: "Licence ended" } });
    fireEvent.click(dialog.getByRole("button", { name: "Block pharmacy" }));
    expect(await screen.findByRole("button", { name: "Unblock pharmacy" })).toBeTruthy();
    expect(posts[0]?.url).toContain("/pharmacy-owners/pharm-1/block");
    expect(posts[0]?.url).not.toContain("block-requests");
    expect(posts).toHaveLength(1);
    expect(posts[0]?.body).toBe('{"reasonCode":"fraud","note":"Licence ended"}');
    expect(screen.getByText("Blocked")).toBeTruthy();
  });

  it("lets platform admin unblock", async () => {
    const posts = renderDetail(
      adminAccount,
      owner({ blockState: "blocked", request: null }),
      owner({ blockState: "clear", request: null }),
    );
    fireEvent.click(await screen.findByRole("button", { name: "Unblock pharmacy" }));
    const dialog = within(await screen.findByRole("dialog", { name: "Unblock Care Pharmacy?" }));
    fireEvent.click(dialog.getByRole("button", { name: "Unblock pharmacy" }));
    expect(dialog.getByText("Write the reason first.")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "New licence" } });
    fireEvent.click(dialog.getByRole("button", { name: "Unblock pharmacy" }));
    expect(await screen.findByRole("button", { name: "Block pharmacy" })).toBeTruthy();
    expect(posts[0]?.url).toContain("/pharmacy-owners/pharm-1/unblock");
    expect(posts[0]?.body).toBe('{"reason":"New licence"}');
    expect(screen.getByText("Active")).toBeTruthy();
  });

  it("shows documents, history, and a failed rejection", async () => {
    sessionStorage.setItem(
      SESSION_STORAGE_KEY,
      JSON.stringify({
        session: {
          accessToken: "access",
          refreshToken: "refresh",
          expiresIn: 900,
          account: adminAccount,
        },
        pinReset: false,
      }),
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const method = input instanceof Request ? input.method : "GET";
        const url = requestUrl(input);
        if (method === "POST") return json({ detail: "Could not update this block" }, 500);
        if (!url.includes("/pharmacy-owners/")) return json({ detail: "Not found" }, 404);
        return json(
          owner({
            blockState: "requested",
            request: {
              id: "req-1",
              reason: "Missing licence",
              requestedAt: "2026-11-12T10:00:00Z",
            },
            documents: [
              "logo",
              "gst",
              "pan",
              "drug-licence",
              "fssai",
              "trade-licence",
              "pharmacist-certificate",
              "signature",
            ].map((slot) => ({
              slot,
              contentType: "image/jpeg",
              url: `/files/${slot}`,
            })),
            reviews: [
              {
                at: "2026-11-01T00:00:00Z",
                stage: "compliance",
                decision: "reject",
                actor: "Nia",
                comment: "Blurry scan",
              },
              {
                at: "2026-11-02T00:00:00Z",
                stage: "admin",
                decision: "approve",
                actor: null,
                comment: null,
              },
            ],
            blockHistory: [
              {
                requestedAt: "2026-11-03T00:00:00Z",
                reason: "Licence",
                status: "rejected",
                requestedBy: "Bo",
                decidedBy: "Ada",
                decidedAt: "2026-11-04T00:00:00Z",
              },
              {
                requestedAt: "2026-11-05T00:00:00Z",
                reason: "Hours",
                status: "approved",
                requestedBy: "Bo",
                decidedBy: null,
                decidedAt: null,
              },
            ],
          }),
        );
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/pharmacies/pharm-1"]}>
          <Routes>
            <Route path="/pharmacies/:pharmacyId" element={<PharmacyDetailPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Blurry scan")).toBeTruthy();
    expect(screen.getByText("rejected · Licence")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Documents" }));
    expect(screen.getByText("Every document slot is stored.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "PAN card" }));
    expect(screen.getByRole("button", { name: "PAN card" }).getAttribute("aria-pressed")).toBe(
      "true",
    );
    fireEvent.click(screen.getByRole("button", { name: "Reject request" }));
    fireEvent.click(
      within(
        await screen.findByRole("dialog", { name: "Reject the block request for Care Pharmacy?" }),
      ).getByRole("button", { name: "Reject request" }),
    );
    expect(await screen.findByText("Could not update this block")).toBeTruthy();
  });

  it("tells staff that a blocked pharmacy is blocked", async () => {
    renderDetail(
      staffAccount,
      owner({
        blockState: "blocked",
        documents: null,
        reviews: null,
        blockHistory: null,
      }),
    );
    expect(await screen.findByText("Blocked.")).toBeTruthy();
    expect(screen.getByText("No review decisions.")).toBeTruthy();
    expect(screen.getByText("No closed block requests.")).toBeTruthy();
  });

  it("reads a stored file with the session bearer and says why another does not open", async () => {
    renderDetail(
      adminAccount,
      owner({
        documents: [
          { slot: "gst", contentType: "application/pdf", url: "/files/gst" },
          { slot: "signature", contentType: "image/png", url: "/files/gone" },
        ],
      }),
      undefined,
      "?tab=documents",
    );
    expect(await screen.findByTitle("GST certificate")).toBeTruthy();
    expect(screen.getByText(/^Logo, .*PAN card, .*Pharmacist certificate$/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Signature" }));
    expect(await screen.findByText("Document was not found")).toBeTruthy();
  });

  it("fetches one licence number with a reason", async () => {
    const posts = renderDetail(adminAccount, owner({ gstin: "•••• F1Z5" }), {
      value: "29ABCDE1234F1Z5",
    });
    fireEvent.click(await screen.findByRole("button", { name: "Show GSTIN" }));
    const dialog = within(await screen.findByRole("dialog", { name: "Show GSTIN?" }));
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Invoice check" } });
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("29ABCDE1234F1Z5")).toBeTruthy();
    expect(posts[0]?.url).toContain("/pharmacy-owners/pharm-1/number");
    expect(posts[0]?.body).toBe('{"field":"gstin","reason":"Invoice check"}');
  });

  it("opens the activity tab for a role with trading figures", async () => {
    renderDetail(adminAccount, owner({ name: " ", documents: [] }));
    expect(await screen.findByRole("heading", { level: 1, name: "+919876543210" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open payouts" }).getAttribute("href")).toBe(
      "/payouts/shops/pharm-1",
    );
    fireEvent.click(screen.getByRole("link", { name: "Documents" }));
    expect(screen.getByText("No documents were stored.")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Activity" }));
    expect(screen.getByRole("group", { name: "Activity period" })).toBeTruthy();
  });

  it("waits until a pharmacy id is present", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PharmacyDetailPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading pharmacy")).toBeTruthy();
  });

  it("shows the load error when the pharmacy cannot be opened", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not open this pharmacy" }, 500)),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/pharmacies/pharm-1"]}>
          <Routes>
            <Route path="/pharmacies/:pharmacyId" element={<PharmacyDetailPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Could not open this pharmacy")).toBeTruthy();
  });
});
