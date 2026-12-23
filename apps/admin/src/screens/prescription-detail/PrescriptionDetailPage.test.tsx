import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import type { PrescriptionDetail, PrescriptionSummary } from "@/libs/types/prescriptions";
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

const summary: PrescriptionSummary = {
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

function blob(type: string) {
  return new Response(new Blob(["bytes"], { type }), {
    status: 200,
    headers: { "content-type": type },
  });
}

function gate() {
  let release: (response: Response) => void = () => {};
  const promise = new Promise<Response>((resolve) => {
    release = resolve;
  });
  return { promise, release: (response: Response) => release(response) };
}

function renderAt(path = "/prescriptions/rx-1") {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/prescriptions/:prescriptionId" element={<PrescriptionDetailPage />} />
          <Route path="/bare" element={<PrescriptionDetailPage />} />
          <Route path="/prescriptions" element={<div>Prescriptions list</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

function stub(
  current: PrescriptionSummary,
  file: Response | Promise<Response> = blob("application/pdf"),
  decision?: PrescriptionDetail | Response,
) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      const method = input instanceof Request ? input.method : "GET";
      if (url.includes("/file")) return file;
      if (method === "POST" && url.includes("/decision")) {
        return decision instanceof Response ? decision : json(decision ?? current);
      }
      return json({ uploads: [current] });
    }),
  );
}

function nameDoctor(name: string) {
  fireEvent.change(screen.getByLabelText("Doctor on the prescription"), {
    target: { value: name },
  });
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("PrescriptionDetailPage", () => {
  it("waits without an id and shows a missing upload", async () => {
    const fetchMock = vi.fn(async () => json({ uploads: [] }));
    vi.stubGlobal("fetch", fetchMock);
    renderAt("/bare");
    expect(screen.getByText("Loading prescription")).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
    cleanup();
    renderAt();
    expect(await screen.findByText("This prescription is not in the upload list.")).toBeTruthy();
  });

  it("shows the load failure", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load this prescription" }, 500)),
    );
    renderAt();
    expect(await screen.findByText("Could not load this prescription")).toBeTruthy();
  });

  it("approves and rejects from the upload list", async () => {
    const approved: PrescriptionDetail = {
      ...summary,
      accountId: "customer-1",
      rejectionReason: null,
      lines: [{ productId: "DR1", name: "Crocin", qty: 2 }],
      status: "approved",
    };
    const rejected: PrescriptionDetail = {
      ...summary,
      accountId: "customer-1",
      status: "rejected",
      rejectionReason: "Blurry",
      lines: [],
    };
    let decision: PrescriptionDetail = approved;
    stub(summary, blob("application/pdf"), approved);
    const fetchMock = vi.mocked(fetch);
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      const method = input instanceof Request ? input.method : "GET";
      if (url.includes("/file")) return blob("application/pdf");
      if (method === "POST") return json(decision);
      return json({ uploads: [summary] });
    });
    renderAt();
    expect(await screen.findByText("+919811111111")).toBeTruthy();
    expect(screen.getByText("rx.pdf")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Approve" })).toHaveProperty("disabled", true);
    fireEvent.change(screen.getByLabelText("Product id"), { target: { value: "DR1" } });
    fireEvent.change(screen.getByLabelText("Quantity"), { target: { value: "0" } });
    fireEvent.change(screen.getByLabelText("Quantity"), { target: { value: "x" } });
    fireEvent.change(screen.getByLabelText("Quantity"), { target: { value: "100" } });
    expect(screen.getByRole("button", { name: "Approve" })).toHaveProperty("disabled", true);
    fireEvent.change(screen.getByLabelText("Quantity"), { target: { value: "2" } });
    fireEvent.change(screen.getByLabelText("Expiry"), { target: { value: "2026-12-31" } });
    expect(screen.getByRole("button", { name: "Approve" })).toHaveProperty("disabled", true);
    nameDoctor("Dr Rao");
    expect(screen.getByRole("button", { name: "Approve" })).toHaveProperty("disabled", false);
    const pending = gate();
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      const method = input instanceof Request ? input.method : "GET";
      if (url.includes("/file")) return blob("application/pdf");
      if (method === "POST") return pending.promise;
      return json({ uploads: [summary] });
    });
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    expect(screen.getByRole("button", { name: "Approve" })).toHaveProperty("disabled", true);
    pending.release(json(approved));
    expect(await screen.findByText("Crocin")).toBeTruthy();
    cleanup();

    decision = rejected;
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      const method = input instanceof Request ? input.method : "GET";
      if (url.includes("/file")) return blob("application/pdf");
      if (method === "POST") return json({ detail: "Could not reject this prescription" }, 500);
      return json({ uploads: [summary] });
    });
    renderAt();
    fireEvent.change(await screen.findByLabelText("Rejection reason"), {
      target: { value: "Blurry" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Could not reject this prescription")).toBeTruthy();
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      const method = input instanceof Request ? input.method : "GET";
      if (url.includes("/file")) return blob("application/pdf");
      if (method === "POST") return json({ detail: "Could not approve this prescription" }, 500);
      return json({ uploads: [summary] });
    });
    fireEvent.change(screen.getByLabelText("Product id"), { target: { value: "DR1" } });
    fireEvent.change(screen.getByLabelText("Expiry"), { target: { value: "2026-12-31" } });
    nameDoctor("Dr Rao");
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    expect(await screen.findByText("Could not approve this prescription")).toBeTruthy();
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      if (url.includes("/file")) return blob("application/pdf");
      if (input instanceof Request && input.method === "POST") return json(rejected);
      return json({ uploads: [summary] });
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Blurry")).toBeTruthy();
  });

  it("approves every medicine on the prescription with the doctor's name", async () => {
    const posts: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        if (request.url.includes("/file")) return blob("application/pdf");
        if (request.method === "POST") {
          posts.push(await request.json());
          return json({ detail: "Stop here" }, 400);
        }
        return json({ uploads: [summary] });
      }),
    );
    renderAt();
    fireEvent.change(await screen.findByLabelText("Product id"), { target: { value: "DR1" } });
    fireEvent.change(screen.getByLabelText("Expiry"), { target: { value: "2026-12-31" } });
    nameDoctor("  Dr Rao ");
    fireEvent.click(screen.getByRole("button", { name: "Add another medicine" }));
    fireEvent.click(screen.getByRole("button", { name: "Add another medicine" }));
    expect(screen.getByRole("button", { name: "Approve" })).toHaveProperty("disabled", true);
    fireEvent.change(screen.getByLabelText("Product id 2"), { target: { value: " DR2 " } });
    fireEvent.change(screen.getByLabelText("Quantity 2"), { target: { value: "3" } });
    fireEvent.click(screen.getByRole("button", { name: "Remove medicine 3" }));
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    expect(await screen.findByText("Stop here")).toBeTruthy();
    expect(posts).toEqual([
      {
        decision: "approve",
        expiresOn: "2026-12-31",
        prescribedBy: "Dr Rao",
        lines: [
          { productId: "DR1", qty: 1 },
          { productId: "DR2", qty: 3 },
        ],
      },
    ]);
  });

  it("previews an image, an unsupported file, and a file error", async () => {
    stub({ ...summary, contentType: "image/png", fileName: "rx.png" }, blob("image/png"));
    renderAt();
    expect(await screen.findByRole("img", { name: "rx.png" })).toBeTruthy();
    cleanup();
    stub({ ...summary, contentType: "text/plain", fileName: "rx.txt" });
    renderAt();
    expect(await screen.findByText("This file cannot be previewed.")).toBeTruthy();
    cleanup();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/file")) return json({ detail: "Missing file" }, 404);
        return json({ uploads: [summary] });
      }),
    );
    renderAt();
    expect(await screen.findByText("Missing file")).toBeTruthy();
    cleanup();
    stub({
      ...summary,
      pages: [
        { index: 0, fileName: "rx.pdf", contentType: "application/pdf" },
        { index: 1, fileName: "page.jpg", contentType: "image/jpeg" },
      ],
    });
    renderAt();
    expect(await screen.findByTitle("rx.pdf")).toBeTruthy();
  });

  it("ignores a file response that arrives after the page closes", async () => {
    const pending = gate();
    stub(summary, pending.promise);
    const view = renderAt();
    expect(await screen.findByText("Opening file")).toBeTruthy();
    view.unmount();
    pending.release(blob("application/pdf"));
    await act(async () => {
      await pending.promise;
    });
    const failed = gate();
    stub(summary, failed.promise);
    const again = renderAt();
    expect(await screen.findByText("Opening file")).toBeTruthy();
    again.unmount();
    failed.release(json({ detail: "Missing file" }, 404));
    await act(async () => {
      await failed.promise;
    });
  });
});
