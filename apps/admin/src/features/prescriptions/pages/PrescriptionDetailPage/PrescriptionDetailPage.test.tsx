import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/app/store";
import { SESSION_STORAGE_KEY } from "@/constants";
import type { Session } from "@/types";
import type { PrescriptionDetail } from "../../types";
import { PrescriptionDetailPage } from "./PrescriptionDetailPage";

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

const detail: PrescriptionDetail = {
  id: "rx-1",
  accountId: "customer-1",
  customerPhone: "+919811111111",
  fileName: "rx.pdf",
  contentType: "application/pdf",
  status: "pending",
  rejectionReason: null,
  createdAt: "2026-11-20T10:00:00Z",
  reviewedAt: null,
  lines: [],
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
      <MemoryRouter initialEntries={["/prescriptions/rx-1"]}>
        <Routes>
          <Route path="/prescriptions/:prescriptionId" element={<PrescriptionDetailPage />} />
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

describe("PrescriptionDetailPage", () => {
  it("approves a stocked medicine from search", async () => {
    const posts: { url: string; raw: string }[] = [];
    let current: PrescriptionDetail = detail;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        let raw = "";
        if (typeof init?.body === "string") raw = init.body;
        else if (input instanceof Request) raw = await input.clone().text();
        if (url.includes("/file")) {
          return new Response(new Blob(["%PDF"]), {
            status: 200,
            headers: { "content-type": "application/pdf" },
          });
        }
        if (url.includes("/medicines")) {
          return json({ medicines: [{ productId: "IN1", name: "Crocin" }] });
        }
        if (method === "POST" && url.includes("/decision")) {
          posts.push({ url, raw });
          current = {
            ...detail,
            status: "approved",
            lines: [{ productId: "IN1", name: "Crocin", qty: 2 }],
          };
          return json(current);
        }
        return json(current);
      }),
    );

    renderPage();
    expect(await screen.findByText("+919811111111")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Medicine"), { target: { value: "crocin" } });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    fireEvent.click(await screen.findByRole("button", { name: "Crocin" }));
    fireEvent.change(screen.getByLabelText("Quantity for Crocin"), { target: { value: "2" } });
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    await waitFor(() => expect(posts).toHaveLength(1));
    expect(JSON.parse(posts[0]?.raw ?? "{}")).toEqual({
      decision: "approve",
      lines: [{ productId: "IN1", qty: 2 }],
    });
    expect(await screen.findByText("Crocin")).toBeTruthy();
    expect(await screen.findByText("2")).toBeTruthy();
  });
});
