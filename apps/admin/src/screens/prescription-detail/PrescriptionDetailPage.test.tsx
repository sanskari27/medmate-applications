import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import * as prescriptionsApi from "@/store/slices/prescriptions";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import type { PrescriptionDetail } from "@/libs/types/prescriptions";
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
          <Route path="/prescriptions" element={<div>Prescriptions list</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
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

function stubDetail(
  current: PrescriptionDetail,
  file: Response | Promise<Response> = blob("application/pdf"),
) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = requestUrl(input);
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      if (url.includes("/file")) return file;
      if (url.includes("/medicines")) return json({ medicines: [] });
      if (method === "POST" && url.includes("/decision")) return json(current);
      return json(current);
    }),
  );
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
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
    fireEvent.click(screen.getByRole("link", { name: "← Prescriptions" }));
    expect(screen.getByText("Prescriptions list")).toBeTruthy();
  });

  it("waits without an id and shows a load failure", async () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PrescriptionDetailPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading prescription")).toBeTruthy();
    cleanup();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load this prescription" }, 500)),
    );
    renderPage();
    expect(await screen.findByText("Could not load this prescription")).toBeTruthy();
  });

  it("shows a rejection and previews an image or an unsupported file", async () => {
    stubDetail(
      {
        ...detail,
        status: "rejected",
        rejectionReason: "Blurry scan",
        contentType: "image/jpeg",
        fileName: "rx.jpg",
        lines: [{ productId: "IN1", name: "Crocin", qty: 2 }],
      },
      blob("image/jpeg"),
    );
    renderPage();
    expect(await screen.findByRole("img", { name: "rx.jpg" })).toBeTruthy();
    expect(screen.getByText("Blurry scan")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Search" })).toBeNull();
    cleanup();

    stubDetail({ ...detail, contentType: "text/plain", fileName: "notes.txt" }, blob("text/plain"));
    renderPage();
    expect(await screen.findByText("This file cannot be previewed.")).toBeTruthy();
  });

  it("reports a string file error and ignores a late file response", async () => {
    stubDetail(detail, json({ detail: "Missing file" }, 500));
    renderPage();
    expect(await screen.findByText("Missing file")).toBeTruthy();
    cleanup();

    vi.spyOn(prescriptionsApi, "readPrescriptionFile").mockImplementation(
      () => (() => ({ unwrap: () => Promise.reject({ nope: true }) })) as never,
    );
    stubDetail(detail);
    renderPage();
    expect(await screen.findByText("Could not open this file")).toBeTruthy();
    cleanup();
    vi.restoreAllMocks();

    const pending = gate();
    stubDetail(detail, pending.promise);
    const view = renderPage();
    expect(await screen.findByText("Opening file")).toBeTruthy();
    view.unmount();
    await act(async () => {
      pending.release(blob("application/pdf"));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });

    const failed = gate();
    stubDetail(detail, failed.promise);
    const again = renderPage();
    expect(await screen.findByText("Opening file")).toBeTruthy();
    again.unmount();
    await act(async () => {
      failed.release(json({ detail: "too late" }, 500));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
  });

  it("shows a search failure, skips a duplicate medicine, and keeps an invalid quantity", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/file")) return blob("application/pdf");
        if (url.includes("/medicines")) return json({ detail: "Search down" }, 500);
        return json(detail);
      }),
    );
    renderPage();
    expect(await screen.findByText("+919811111111")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Medicine"), { target: { value: "crocin" } });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    expect(await screen.findByText("Search down")).toBeTruthy();
    cleanup();

    vi.spyOn(prescriptionsApi, "searchPrescriptionMedicines").mockImplementation(
      () => (() => ({ error: { message: "bad" }, payload: { nope: true } })) as never,
    );
    stubDetail(detail);
    renderPage();
    expect(await screen.findByLabelText("Medicine")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    expect(await screen.findByText("Could not search medicines")).toBeTruthy();
    cleanup();
    vi.restoreAllMocks();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/file")) return blob("application/pdf");
        if (url.includes("/medicines")) {
          return json({
            medicines: [
              { productId: "IN1", name: "Crocin" },
              { productId: "IN2", name: "Dolo" },
            ],
          });
        }
        return json(detail);
      }),
    );
    renderPage();
    fireEvent.change(await screen.findByLabelText("Medicine"), { target: { value: "med" } });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    fireEvent.click(await screen.findByRole("button", { name: "Crocin" }));
    fireEvent.click(screen.getByRole("button", { name: "Crocin" }));
    fireEvent.click(screen.getByRole("button", { name: "Dolo" }));
    expect(screen.getAllByLabelText("Quantity for Crocin")).toHaveLength(1);
    fireEvent.change(screen.getByLabelText("Quantity for Dolo"), { target: { value: "0" } });
    expect((screen.getByLabelText("Quantity for Dolo") as HTMLInputElement).value).toBe("1");
    fireEvent.change(screen.getByLabelText("Quantity for Crocin"), { target: { value: "3" } });
    expect((screen.getByLabelText("Quantity for Crocin") as HTMLInputElement).value).toBe("3");
  });

  it("rejects a prescription and surfaces approve and reject failures", async () => {
    const posts: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        if (url.includes("/file")) return blob("application/pdf");
        if (method === "POST" && url.includes("/decision")) {
          const raw = input instanceof Request ? await input.clone().text() : "";
          posts.push(raw);
          if (raw.includes("reject")) {
            return json({ ...detail, status: "rejected", rejectionReason: "Too blurry" });
          }
          return json({ detail: "Approve failed" }, 500);
        }
        return json(detail);
      }),
    );
    renderPage();
    expect(await screen.findByLabelText("Rejection reason")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Reject" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    fireEvent.change(screen.getByLabelText("Rejection reason"), {
      target: { value: "Too blurry" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Too blurry")).toBeTruthy();
    expect(posts.some((raw) => raw.includes("reject"))).toBe(true);
    cleanup();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        if (url.includes("/file")) return blob("application/pdf");
        if (url.includes("/medicines"))
          return json({ medicines: [{ productId: "IN1", name: "Crocin" }] });
        if (method === "POST") return json({ detail: "Approve failed" }, 500);
        return json(detail);
      }),
    );
    renderPage();
    fireEvent.change(await screen.findByLabelText("Medicine"), { target: { value: "crocin" } });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    fireEvent.click(await screen.findByRole("button", { name: "Crocin" }));
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    expect(await screen.findByText("Approve failed")).toBeTruthy();
    cleanup();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = init?.method ?? (input instanceof Request ? input.method : "GET");
        if (url.includes("/file")) return blob("application/pdf");
        if (method === "POST") return json({ detail: "Reject failed" }, 500);
        return json(detail);
      }),
    );
    renderPage();
    fireEvent.change(await screen.findByLabelText("Rejection reason"), { target: { value: "No" } });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Reject failed")).toBeTruthy();
    cleanup();

    vi.spyOn(prescriptionsApi, "decidePrescription").mockImplementation(
      () => (() => ({ error: { message: "bad" }, payload: { nope: true } })) as never,
    );
    stubDetail(detail);
    renderPage();
    fireEvent.change(await screen.findByLabelText("Rejection reason"), { target: { value: "No" } });
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Could not reject this prescription")).toBeTruthy();
    cleanup();

    vi.spyOn(prescriptionsApi, "decidePrescription").mockImplementation(
      () => (() => ({ error: { message: "bad" }, payload: null })) as never,
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/file")) return blob("application/pdf");
        if (url.includes("/medicines"))
          return json({ medicines: [{ productId: "IN1", name: "Crocin" }] });
        return json(detail);
      }),
    );
    renderPage();
    fireEvent.change(await screen.findByLabelText("Medicine"), { target: { value: "crocin" } });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    fireEvent.click(await screen.findByRole("button", { name: "Crocin" }));
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    expect(await screen.findByText("Could not approve this prescription")).toBeTruthy();
  });
});
