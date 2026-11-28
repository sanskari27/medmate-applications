import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/app/store";
import { SESSION_STORAGE_KEY } from "@/constants";
import type { Session } from "@/types";
import type { MedicineRequestDetail } from "../../types";
import { MedicineRequestDetailPage } from "./MedicineRequestDetailPage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "staff",
    phone: "+919876543210",
    displayName: "Pia",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: ["pharmacist"],
    permissions: [],
    pinSetupRequired: false,
  },
};

const detail: MedicineRequestDetail = {
  id: "rq-1",
  accountId: "customer-1",
  customerPhone: "+919811111111",
  name: "Thyronorm 50",
  details: null,
  qty: 2,
  prescription: "unsure",
  prescriptionUploadId: null,
  timing: "asap",
  neededAt: null,
  addressId: "address-1",
  addressLine: "Home · Flat 302",
  phone: "+919845012345",
  note: null,
  status: "pending",
  rejectionReason: null,
  productId: null,
  productName: null,
  createdAt: "2026-11-20T10:00:00Z",
  reviewedAt: null,
};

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

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/medicine-requests/rq-1"]}>
        <Routes>
          <Route path="/medicine-requests/:requestId" element={<MedicineRequestDetailPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("MedicineRequestDetailPage", () => {
  it("attaches a stocked medicine before completing the request", async () => {
    const posts: { url: string; raw: string }[] = [];
    let current: MedicineRequestDetail = detail;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        let raw = "";
        if (typeof init?.body === "string") raw = init.body;
        else if (input instanceof Request) raw = await input.clone().text();
        if (url.includes("/medicines")) {
          return json({ medicines: [{ productId: "IN1", name: "Crocin" }] });
        }
        if (method === "POST" && url.includes("/decision")) {
          posts.push({ url, raw });
          current = {
            ...detail,
            status: "completed",
            productId: "IN1",
            productName: "Crocin",
          };
          return json(current);
        }
        return json(current);
      }),
    );

    renderPage();
    expect(await screen.findByText(/Thyronorm 50/)).toBeTruthy();
    expect((screen.getByRole("button", { name: "Complete" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    fireEvent.change(screen.getByLabelText("Medicine"), { target: { value: "crocin" } });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    fireEvent.click(await screen.findByRole("button", { name: "Crocin" }));
    expect(screen.getByText("Attached: Crocin × 2")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Complete" }));
    await waitFor(() => expect(posts).toHaveLength(1));
    expect(JSON.parse(posts[0]?.raw ?? "{}")).toEqual({
      decision: "complete",
      productId: "IN1",
    });
    expect(await screen.findByText("Crocin · 2")).toBeTruthy();
  });
});
