import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import * as ridersApi from "@/store/slices/riders";
import { RiderDetailPage } from "./RiderDetailPage";

const accountId = "rider-1";

function rider(overrides: Record<string, unknown> = {}) {
  return {
    accountId,
    phone: "919800000001",
    partnerType: "DELIVERY_PARTNER",
    name: "Ria Rider",
    whatsappNumber: "919800000002",
    email: "ria@example.com",
    aadhaarNumber: "XXXXXXXX1234",
    panNumber: "ABCDE1234F",
    drivingLicenceNumber: "DL1",
    registrationCertificateNumber: "RC1",
    dateOfBirth: "1990-01-01",
    emergencyPhone: "919800000003",
    referralCode: "REF",
    policeConsent: true,
    payoutKind: "bank",
    accountHolder: "Ria",
    accountNumber: "001",
    ifsc: "HDFC0001",
    upiId: "ria@upi",
    payoutAccepted: true,
    documents: {
      aadhaar: null,
      pan: "/files/pan.jpg",
    },
    photos: [
      { id: "photo-12345678", latitude: 12.9716, longitude: 77.5946, url: "/files/photo.jpg" },
    ],
    verificationStatus: "pending",
    online: true,
    submittedAt: "2026-03-01T10:00:00Z",
    reviewedAt: "2026-03-02T10:00:00Z",
    reviewComment: "Looks good",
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

function blob(type = "image/jpeg") {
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

function renderRider(path = `/riders/${accountId}`) {
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/riders/:accountId" element={<RiderDetailPage />} />
          <Route path="/riders" element={<div>Riders list</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

function stubRider(
  body: unknown,
  options: {
    file?: (url: string) => Response | Promise<Response>;
    review?: () => Response | Promise<Response>;
  } = {},
) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = requestUrl(input);
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      if (method === "POST" && url.includes("/review"))
        return (options.review ?? (() => json({ ok: true })))();
      if (url.includes("/files/")) return (options.file ?? (() => blob()))(url);
      if (url.includes(`/api/v1/admin/riders/${accountId}`)) return json(body);
      return json({ detail: "Not found" }, 404);
    }),
  );
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("RiderDetailPage", () => {
  it("shows the load failure for the rider in the route", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("nope", { status: 500 })),
    );
    renderRider();
    expect(await screen.findByText("Could not open this rider")).toBeTruthy();
  });

  it("shows the identity and bank numbers and says the Aadhaar is shortened", async () => {
    stubRider(rider());
    renderRider();
    const label = await screen.findByText("Aadhaar (last 4 digits only)");
    expect(within(label.closest("div")!).getByText("XXXXXXXX1234")).toBeTruthy();
    for (const value of ["ABCDE1234F", "001", "HDFC0001", "ria@upi"]) {
      expect(screen.getByText(value)).toBeTruthy();
    }
  });

  it("waits until a rider id is present", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <RiderDetailPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading rider")).toBeTruthy();
  });

  it("shows a rider who is not waiting for review", async () => {
    stubRider(
      rider({
        name: null,
        verificationStatus: "approved",
        policeConsent: false,
        payoutAccepted: false,
        online: false,
        submittedAt: null,
        photos: [],
        documents: {},
        partnerType: null,
        payoutKind: null,
      }),
    );
    renderRider();
    expect(await screen.findByText("This rider is not waiting for review.")).toBeTruthy();
    expect(screen.getByText("Not submitted yet")).toBeTruthy();
    expect(screen.getByText("No photos were stored.")).toBeTruthy();
    expect(screen.getByText("No documents were stored.")).toBeTruthy();
    expect(screen.getAllByText("No").length).toBeGreaterThanOrEqual(3);
    expect(screen.queryByRole("button", { name: "Approve" })).toBeNull();
    fireEvent.click(screen.getByRole("link", { name: "← Riders" }));
    expect(screen.getByText("Riders list")).toBeTruthy();
  });

  it("approves a pending rider after previewing documents and photos", async () => {
    stubRider(rider());
    renderRider();
    expect(await screen.findByRole("img", { name: "Rider photo" })).toBeTruthy();
    expect(screen.getByText(/Photo photo-12/)).toBeTruthy();
    expect(screen.getByText(/12\.97160, 77\.59460/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "PAN" }));
    expect(await screen.findByRole("img", { name: "PAN" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Aadhaar" }));
    expect(screen.getAllByText("Yes").length).toBeGreaterThanOrEqual(3);
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    const dialog = await screen.findByRole("dialog", { name: "Approve this rider?" });
    fireEvent.click(document.querySelector("[data-slot='modal-overlay']")!);
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Approve this rider?" })).getByRole(
        "button",
        { name: "Approve" },
      ),
    );
    expect(await screen.findByText("Riders list")).toBeTruthy();
    expect(dialog).toBeTruthy();
  });

  it("requires a comment before rejecting and then rejects", async () => {
    stubRider(rider({ name: "   " }));
    renderRider();
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    fireEvent.change(screen.getByLabelText("Rejection comment"), { target: { value: "   " } });
    fireEvent.click(screen.getByRole("button", { name: "Reject rider" }));
    const dialog = await screen.findByRole("dialog", { name: "Reject this rider?" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Reject rider" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Reject this rider?" })).getByRole(
        "button",
        { name: "Reject rider" },
      ),
    );
    expect(await screen.findByText("A comment is required.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Rejection comment"), {
      target: { value: "Not eligible" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject rider" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Reject this rider?" })).getByRole(
        "button",
        { name: "Reject rider" },
      ),
    );
    expect(await screen.findByText("Riders list")).toBeTruthy();
  });

  it("keeps the confirm dialog open while a review is saving and then shows the error", async () => {
    const review = gate();
    stubRider(rider(), { review: () => review.promise });
    renderRider();
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    const dialog = await screen.findByRole("dialog", { name: "Approve this rider?" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Approve" }));
    const saving = await waitFor(() => {
      const button = within(screen.getByRole("dialog", { name: "Approve this rider?" })).getByRole(
        "button",
        { name: "Approve" },
      ) as HTMLButtonElement;
      expect(button.disabled).toBe(true);
      return button;
    });
    // ConfirmDialog swallows overlay and Escape while busy, so the saving branch of onClose is only reachable through the prop.
    type Fiber = {
      return?: Fiber;
      alternate?: Fiber;
      memoizedProps?: { onClose?: () => void; busy?: boolean };
      pendingProps?: { onClose?: () => void; busy?: boolean };
    };
    const fiberKey = Object.keys(saving).find((name) => name.startsWith("__reactFiber"));
    let fiber: Fiber | undefined = fiberKey
      ? (saving as unknown as Record<string, Fiber>)[fiberKey]
      : undefined;
    let closedWhileSaving = false;
    for (let hops = 0; fiber && hops < 25; hops += 1) {
      const props = [fiber.memoizedProps, fiber.pendingProps, fiber.alternate?.memoizedProps].find(
        (candidate) => candidate?.busy && candidate.onClose,
      );
      if (props?.onClose) {
        props.onClose();
        closedWhileSaving = true;
        break;
      }
      fiber = fiber.return;
    }
    expect(closedWhileSaving).toBe(true);
    expect(screen.getByRole("dialog", { name: "Approve this rider?" })).toBeTruthy();
    await act(async () => {
      review.release(json({ detail: "Review failed" }, 500));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
    expect(await screen.findByText("Review failed")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    expect(
      within(await screen.findByRole("dialog", { name: "Approve this rider?" })).getByText(
        "Review failed",
      ),
    ).toBeTruthy();
  });

  it("shows a rejection failure", async () => {
    stubRider(rider(), { review: () => json({ detail: "Reject failed" }, 500) });
    renderRider();
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    fireEvent.change(screen.getByLabelText("Rejection comment"), { target: { value: "No" } });
    fireEvent.click(screen.getByRole("button", { name: "Reject rider" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Reject this rider?" })).getByRole(
        "button",
        { name: "Reject rider" },
      ),
    );
    expect(await screen.findByText("Reject failed")).toBeTruthy();
  });

  it("hides the preview when the document slot name is blank", async () => {
    stubRider(rider({ photos: [], documents: { "": "/files/blank.jpg" } }));
    renderRider();
    expect(await screen.findByText("Ria Rider")).toBeTruthy();
    expect(screen.queryByText("No documents were stored.")).toBeNull();
  });

  it("shows file failures and ignores a response after close", async () => {
    stubRider(rider(), { file: () => json({ detail: "Photo blocked" }, 500) });
    renderRider();
    expect(await screen.findByText("Photo blocked")).toBeTruthy();
    cleanup();

    vi.spyOn(ridersApi, "readRiderFile").mockImplementation(
      () => (() => ({ unwrap: () => Promise.reject({ nope: true }) })) as never,
    );
    stubRider(rider());
    renderRider();
    expect(await screen.findByText("Could not open this file")).toBeTruthy();
    cleanup();
    vi.restoreAllMocks();

    const pending = gate();
    stubRider(rider(), { file: () => pending.promise });
    const view = renderRider();
    expect(await screen.findByText("Ria Rider")).toBeTruthy();
    view.unmount();
    await act(async () => {
      pending.release(blob());
      await new Promise((resolve) => setTimeout(resolve, 0));
    });

    const failed = gate();
    stubRider(rider(), { file: () => failed.promise });
    const again = renderRider();
    expect(await screen.findByText("Ria Rider")).toBeTruthy();
    again.unmount();
    await act(async () => {
      failed.release(json({ detail: "too late" }, 500));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
  });
});
