import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import * as ridersApi from "@/store/slices/riders";
import { RiderDetailPage } from "./RiderDetailPage";
import { signInAs } from "../../../test-rights";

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
    panNumber: "•••• 234F",
    drivingLicenceNumber: "•••• 2345",
    registrationCertificateNumber: "•••• 1234",
    dateOfBirth: "1990-01-01",
    emergencyPhone: "919800000003",
    referralCode: "REF",
    policeConsent: true,
    payoutKind: "bank",
    accountHolder: "Ria",
    accountNumber: "•••• 9012",
    ifsc: "HDFC0001",
    upiId: "••••",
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

function renderRider(path = `/riders/${accountId}`, role = "compliance") {
  signInAs(role);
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

async function approve() {
  fireEvent.click(screen.getByRole("button", { name: "Approve" }));
  fireEvent.click(
    within(await screen.findByRole("dialog", { name: "Approve this rider?" })).getByRole("button", {
      name: "Approve rider",
    }),
  );
}

function stubRider(
  body: unknown,
  options: {
    file?: (url: string) => Response | Promise<Response>;
    review?: () => Response | Promise<Response>;
    queue?: string[];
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
      if (url.includes("/riders/rider-2")) {
        return json(rider({ accountId: "rider-2", name: "Next Rider", documents: {} }));
      }
      if (url.includes("status=pending")) {
        return json({ riders: (options.queue ?? []).map((id) => ({ accountId: id })) });
      }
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
  // 01 AC-1
  it("shows finance only the bank details of a rider", async () => {
    stubRider(rider({ documents: {}, photos: [] }));
    renderRider(undefined, "finance");
    expect(await screen.findByText("Bank details for payments")).toBeTruthy();
    expect(screen.getByText("HDFC0001")).toBeTruthy();
    expect(screen.queryByText("PAN")).toBeNull();
    expect(screen.queryByText("Geotagged photos")).toBeNull();
    expect(screen.queryByRole("link", { name: "Documents" })).toBeNull();
    expect(screen.getByText("919800000001")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Approve" })).toBeNull();
  });

  it("shows the load failure for the rider in the route", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("nope", { status: 500 })),
    );
    renderRider();
    expect(await screen.findByText("Could not open this rider")).toBeTruthy();
  });

  // 03 AC-7 and APR-7
  it("puts new bank details on hold until finance has called the old number", async () => {
    const change = {
      id: "change-1",
      changedAt: "2026-12-24T04:00:00Z",
      phone: "919800000009",
      first: false,
      sameLook: true,
      payoutKind: "bank",
      accountHolder: "Somebody New",
      accountNumber: "•••• 5555",
      ifsc: "ICIC0009",
      upiId: null,
    };
    const sent: [string, unknown][] = [];
    let body: Record<string, unknown> = rider({ bankChange: change });
    let refuse = true;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        if (request.method !== "POST") return json(body);
        sent.push([new URL(request.url).pathname, await request.json()]);
        if (request.url.endsWith("/number")) return json({ value: "5555 full" });
        if (refuse) return json({ detail: "This changed" }, 409);
        body = rider({ bankChange: null });
        return json(body);
      }),
    );
    renderRider(undefined, "finance");
    const section = (
      await screen.findByRole("heading", { name: "New bank details, on hold" })
    ).closest("section")!;
    expect(within(section).getByText("919800000009")).toBeTruthy();
    expect(within(section).getByText("Somebody New")).toBeTruthy();
    expect(within(section).getByText("Ends in 5555")).toBeTruthy();
    expect(within(section).getByText(/^Changed\. It only looks like the old one/)).toBeTruthy();
    fireEvent.click(within(section).getByRole("button", { name: "Show new account number" }));
    let dialog = within(await screen.findByRole("dialog"));
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Call" } });
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("5555 full")).toBeTruthy();
    expect(sent[0]).toEqual([
      "/api/v1/admin/riders/rider-1/number",
      { field: "newAccountNumber", reason: "Call" },
    ]);

    fireEvent.click(screen.getByRole("button", { name: "Refuse bank details" }));
    dialog = within(await screen.findByRole("dialog", { name: "Refuse the new bank details?" }));
    expect(dialog.getByText(/^The old details are used again/)).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Go back" }));
    fireEvent.click(screen.getByRole("button", { name: "Confirm bank details" }));
    dialog = within(await screen.findByRole("dialog", { name: "Confirm the new bank details?" }));
    expect(dialog.getByText(/said on 919800000009 that the change is right/)).toBeTruthy();
    const yes = dialog.getByRole("button", { name: "Confirm bank details" });
    fireEvent.click(yes);
    expect(dialog.getByText("Write the result of the call first.")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Result of the call"), { target: { value: "Yes" } });
    fireEvent.click(yes);
    expect(await dialog.findByText("This changed")).toBeTruthy();
    refuse = false;
    fireEvent.click(yes);
    expect(await screen.findByText("The new bank details are confirmed.")).toBeTruthy();
    expect(sent.at(-1)).toEqual([
      "/api/v1/admin/riders/rider-1/bank-change/change-1/confirm",
      { reason: "Yes" },
    ]);
    expect(screen.queryByRole("heading", { name: "New bank details, on hold" })).toBeNull();
  });

  it("warns an admin on every tab, and says what a refusal of the first details does", async () => {
    const change = {
      id: "change-1",
      changedAt: "2026-12-24T04:00:00Z",
      phone: "919800000009",
      first: true,
      sameLook: false,
      payoutKind: "upi",
      accountHolder: null,
      accountNumber: null,
      ifsc: null,
      upiId: "•••• @new",
    };
    let body: Record<string, unknown> = rider({ bankChange: change });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (requestUrl(input).includes("/staff/role-guide")) {
          return json({
            roles: [{ key: "finance", label: "Finance" }],
            rights: [{ key: "rider-bank:act", area: "Riders", roles: ["finance"] }],
          });
        }
        if ((input as Request).method === "POST") body = rider({ bankChange: null });
        return json(body);
      }),
    );
    renderRider(undefined, "admin");
    fireEvent.click(await screen.findByRole("link", { name: "Open the bank details" }));
    expect(
      await screen.findByRole("heading", { name: "First bank details, on hold" }),
    ).toBeTruthy();
    expect(screen.getByRole("button", { name: "Show new UPI id" })).toBeTruthy();
    expect(screen.queryByText(/It only looks like the old one/)).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Refuse bank details" }));
    const dialog = within(await screen.findByRole("dialog"));
    expect(dialog.getByText(/must add them again\.$/)).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Result of the call"), { target: { value: "No" } });
    fireEvent.click(dialog.getByRole("button", { name: "Refuse bank details" }));
    expect(await screen.findByText("The new bank details are refused.")).toBeTruthy();
    cleanup();
    body = rider({ bankChange: change });
    renderRider("/riders/rider-1?tab=money", "compliance");
    expect(
      await screen.findByRole("heading", { name: "First bank details, on hold" }),
    ).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Confirm bank details" })).toBeNull();
    expect(
      await screen.findByText(/Somebody must call the rider before they are used.*for Finance\./),
    ).toBeTruthy();
  });

  it("loads the rider again when somebody else has decided about the bank details", async () => {
    const bankChange = {
      id: "change-1",
      changedAt: "2026-12-24T04:00:00Z",
      phone: "919800000009",
      first: false,
      sameLook: false,
      payoutKind: "upi",
      accountHolder: null,
      accountNumber: null,
      ifsc: null,
      upiId: "ra•••@okaxis",
    };
    let body: Record<string, unknown> = rider({ bankChange });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if ((input as Request).method !== "POST") return json(body);
        body = rider({ bankChange: null });
        return json({ detail: "Somebody else decided this" }, 409);
      }),
    );
    renderRider(undefined, "finance");
    fireEvent.click(await screen.findByRole("button", { name: "Confirm bank details" }));
    const dialog = within(await screen.findByRole("dialog"));
    fireEvent.change(dialog.getByLabelText("Result of the call"), { target: { value: "Yes" } });
    fireEvent.click(dialog.getByRole("button", { name: "Confirm bank details" }));
    await vi.waitFor(() =>
      expect(screen.queryByRole("heading", { name: "New bank details, on hold" })).toBeNull(),
    );
    expect(screen.getByText("Somebody else decided this")).toBeTruthy();
  });

  // fix round 2, N-1
  it("asks for a new call when the rider changes the details again during the decision", async () => {
    const bankChange = {
      id: "change-1",
      changedAt: "2026-12-24T04:00:00Z",
      phone: "919800000009",
      first: false,
      sameLook: true,
      payoutKind: "upi",
      accountHolder: null,
      accountNumber: null,
      ifsc: null,
      upiId: "ra•••@okaxis",
    };
    let body: Record<string, unknown> = rider({ bankChange });
    const sent: [string, unknown][] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input as Request;
        if (request.method !== "POST") return json(body);
        if (request.url.endsWith("/number")) return json({ value: "The full number" });
        sent.push([new URL(request.url).pathname, await request.json()]);
        if (sent.length > 1) {
          body = rider({ bankChange: null });
          return json(body);
        }
        // The new details look the same when they are masked.
        body = rider({ bankChange: { ...bankChange, id: "change-2" } });
        return json({ detail: "This changed" }, 409);
      }),
    );
    renderRider(undefined, "finance");
    for (const name of ["Show new UPI id", "Show account number"]) {
      fireEvent.click(await screen.findByRole("button", { name }));
      const show = within(await screen.findByRole("dialog"));
      fireEvent.change(show.getByLabelText("Reason"), { target: { value: "Call" } });
      fireEvent.click(show.getByRole("button", { name: "Show number" }));
      await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    }
    expect(screen.getAllByText("The full number")).toHaveLength(2);
    const open = async () => {
      fireEvent.click(await screen.findByRole("button", { name: "Confirm bank details" }));
      return within(await screen.findByRole("dialog"));
    };
    let dialog = await open();
    fireEvent.change(dialog.getByLabelText("Result of the call"), { target: { value: "Yes" } });
    fireEvent.click(dialog.getByRole("button", { name: "Confirm bank details" }));
    const news = await screen.findByText(
      "The rider changed the bank details again. Call the rider again before you decide about them.",
    );
    expect(news.closest('[role="alert"]')).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.queryByText("The full number")).toBeNull();
    expect(sent).toHaveLength(1);

    dialog = await open();
    expect(dialog.getByLabelText("Result of the call")).toHaveProperty("value", "");
    fireEvent.change(dialog.getByLabelText("Result of the call"), { target: { value: "Again" } });
    fireEvent.click(dialog.getByRole("button", { name: "Confirm bank details" }));
    expect(await screen.findByText("The new bank details are confirmed.")).toBeTruthy();
    expect(screen.queryByText(/^The rider changed the bank details again/)).toBeNull();
    expect(sent.map(([path]) => path)).toEqual([
      "/api/v1/admin/riders/rider-1/bank-change/change-1/confirm",
      "/api/v1/admin/riders/rider-1/bank-change/change-2/confirm",
    ]);
  });

  // 02 AC-6
  it("masks the identity and bank numbers, and fetches each one with a reason", async () => {
    const sent: unknown[] = [];
    stubRider(rider());
    const load = vi.mocked(fetch).getMockImplementation()!;
    vi.mocked(fetch).mockImplementation(async (input, init) => {
      if (!requestUrl(input).endsWith(`/riders/${accountId}/number`)) return load(input, init);
      sent.push(await (input as Request).json());
      return json({ value: "Full value" });
    });
    renderRider();
    const label = await screen.findByText("Aadhaar");
    expect(within(label.closest("div")!).getByText("Ends in 1234")).toBeTruthy();
    expect(screen.queryByText("ABCDE1234F")).toBeNull();
    async function show(name: string) {
      fireEvent.click(screen.getByRole("button", { name: `Show ${name}` }));
      const dialog = within(await screen.findByRole("dialog", { name: `Show ${name}?` }));
      fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Check" } });
      fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
      expect(await screen.findByText("Full value")).toBeTruthy();
      fireEvent.click(screen.getByRole("button", { name: `Hide ${name}` }));
    }
    await show("PAN");
    fireEvent.click(screen.getByRole("link", { name: "Money" }));
    await show("account number");
    expect(screen.getByRole("button", { name: "Show UPI id" })).toBeTruthy();
    expect(sent).toEqual([
      { field: "panNumber", reason: "Check" },
      { field: "accountNumber", reason: "Check" },
    ]);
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
        aadhaarNumber: null,
        photos: [],
        documents: {},
        partnerType: null,
        payoutKind: null,
      }),
    );
    renderRider();
    expect(await screen.findByText("This rider is not waiting for review.")).toBeTruthy();
    expect(screen.getByText("Not submitted yet")).toBeTruthy();
    expect(screen.getAllByText("No").length).toBe(2);
    expect(screen.queryByRole("button", { name: "Approve" })).toBeNull();
    fireEvent.click(screen.getByRole("link", { name: "Documents" }));
    expect(screen.getByText("No photos were stored.")).toBeTruthy();
    expect(screen.getByText("No documents were stored.")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Money" }));
    expect(screen.getByText("No")).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Riders" }));
    expect(screen.getByText("Riders list")).toBeTruthy();
  });

  it("approves a pending rider after previewing documents and photos", async () => {
    stubRider(rider());
    renderRider(`/riders/${accountId}?tab=documents`);
    expect(await screen.findByRole("img", { name: "Rider photo" })).toBeTruthy();
    expect(screen.getByText(/Photo photo-12/)).toBeTruthy();
    expect(screen.getByText(/12\.97160, 77\.59460/)).toBeTruthy();
    expect(screen.getByText("No file is stored for Aadhaar.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "PAN" }));
    expect(await screen.findByRole("img", { name: "PAN" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Approve this rider?" })).getByRole(
        "button",
        {
          name: "Go back",
        },
      ),
    );
    expect(screen.queryByRole("dialog")).toBeNull();
    await approve();
    expect(await screen.findByText("Riders list")).toBeTruthy();
  });

  // 04 rule 3
  it("opens the next pending rider after a decision", async () => {
    stubRider(rider(), { queue: [accountId, "rider-2"] });
    renderRider();
    await screen.findByRole("button", { name: "Approve" });
    await approve();
    expect(await screen.findByText("Ria Rider is approved. This is the next one.")).toBeTruthy();
    // The notice comes with the navigation, and the next rider is still loading then.
    expect(await screen.findByRole("heading", { name: "Next Rider" })).toBeTruthy();
  });

  // 04 rule 7
  it("keeps reject apart from approve", async () => {
    stubRider(rider());
    renderRider();
    const actions = await screen.findByRole("group", { name: "Actions" });
    const reject = within(actions).getByRole("button", { name: "Reject" });
    expect(reject.parentElement!.className).toContain("ml-auto");
  });

  it("requires a comment before rejecting and then rejects", async () => {
    stubRider(rider({ name: "   " }));
    renderRider();
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    const dialog = await screen.findByRole("dialog", { name: "Reject this rider?" });
    const field = within(dialog).getByLabelText("Rejection comment");
    expect(field.getAttribute("maxlength")).toBe("2000");
    fireEvent.change(field, { target: { value: "   " } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Reject rider" }));
    expect(within(dialog).getByText("Write the rejection comment first.")).toBeTruthy();
    fireEvent.change(field, { target: { value: "Not eligible" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Reject rider" }));
    expect(await screen.findByText("Riders list")).toBeTruthy();
  });

  it("keeps the dialog open while a review is saving and then shows the error", async () => {
    const review = gate();
    stubRider(rider(), { review: () => review.promise });
    renderRider();
    await screen.findByRole("button", { name: "Approve" });
    await approve();
    const dialog = await screen.findByRole("dialog", { name: "Approve this rider?" });
    fireEvent.keyDown(document, { key: "Escape" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Go back" }));
    expect(await screen.findByRole("dialog", { name: "Approve this rider?" })).toBeTruthy();
    await act(async () => {
      review.release(json({ detail: "Review failed" }, 500));
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
    expect(await within(dialog).findByText("Review failed")).toBeTruthy();
  });

  it("shows a rejection failure", async () => {
    stubRider(rider(), { review: () => json({ detail: "Reject failed" }, 500) });
    renderRider();
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    const dialog = await screen.findByRole("dialog", { name: "Reject this rider?" });
    fireEvent.change(within(dialog).getByLabelText("Rejection comment"), {
      target: { value: "No" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Reject rider" }));
    expect(await within(dialog).findByText("Reject failed")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Go back" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("hides the preview when the document slot name is blank", async () => {
    stubRider(rider({ photos: [], documents: { "": "/files/blank.jpg" } }));
    renderRider(`/riders/${accountId}?tab=documents`);
    expect(await screen.findByRole("heading", { name: "Ria Rider" })).toBeTruthy();
    expect(screen.queryByText("No documents were stored.")).toBeNull();
    expect(screen.queryByText("Opening file")).toBeNull();
  });

  it("shows file failures and ignores a response after close", async () => {
    const documents = `/riders/${accountId}?tab=documents`;
    stubRider(rider(), { file: () => json({ detail: "Photo blocked" }, 500) });
    renderRider(documents);
    expect(await screen.findByText("Photo blocked")).toBeTruthy();
    cleanup();

    vi.spyOn(ridersApi, "readRiderFile").mockImplementation(
      () => (() => ({ unwrap: () => Promise.reject({ nope: true }) })) as never,
    );
    stubRider(rider());
    renderRider(documents);
    expect(await screen.findByText("Could not open this file")).toBeTruthy();
    cleanup();
    vi.restoreAllMocks();

    const pending = gate();
    stubRider(rider(), { file: () => pending.promise });
    const view = renderRider(documents);
    expect(await screen.findByRole("heading", { name: "Ria Rider" })).toBeTruthy();
    view.unmount();
    await act(async () => {
      pending.release(blob());
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
  });
});
