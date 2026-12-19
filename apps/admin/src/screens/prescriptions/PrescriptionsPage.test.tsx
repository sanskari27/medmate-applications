import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { PrescriptionsPage } from "./PrescriptionsPage";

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

const pending = {
  id: "rx-1",
  customerPhone: "+919811111111",
  fileName: "rx.pdf",
  contentType: "application/pdf",
  status: "pending",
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

function Opened() {
  const { prescriptionId } = useParams();
  return <div>Opened {prescriptionId}</div>;
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/prescriptions"]}>
        <Routes>
          <Route path="/prescriptions" element={<PrescriptionsPage />} />
          <Route path="/prescriptions/:prescriptionId" element={<Opened />} />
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

describe("PrescriptionsPage", () => {
  it("lists a pending upload and opens it", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("status=pending")) return json({ uploads: [pending] });
        return json({ uploads: [] });
      }),
    );

    renderPage();
    expect(await screen.findByText("+919811111111")).toBeTruthy();
    expect(screen.getByText("rx.pdf")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "+919811111111" }).closest("tr")!);
    expect(await screen.findByText("Opened rx-1")).toBeTruthy();
  });

  it("shows an empty queue", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ uploads: [] })),
    );
    renderPage();
    expect(await screen.findByText("No prescriptions are waiting.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Approved" }));
    expect(await screen.findByText("No prescriptions match this filter.")).toBeTruthy();
  });

  it("counts more than one upload and shows a load failure", async () => {
    const second = { ...pending, id: "rx-2", customerPhone: "+919822222222", fileName: "b.pdf" };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (!url.includes("status=")) return json({ detail: "Prescriptions are down" }, 500);
        return json({ uploads: [pending, second] });
      }),
    );
    renderPage();
    expect(await screen.findByText("2 prescriptions in this view")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    expect(await screen.findByText("Prescriptions are down")).toBeTruthy();
  });
});
