import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { serve } from "../../../test-page";
import { signInAs } from "../../../test-rights";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Account, Session } from "@/libs/types";
import { ReviewDetailPage } from "./ReviewDetailPage";
import { ReviewsPage } from "@/screens/reviews/ReviewsPage";
import { rightsOf } from "../../../test-rights";

const adminAccount: Account = {
  id: "account-id",
  accountType: "admin",
  phone: "+919876543210",
  displayName: "Ada",
  pharmacyId: null,
  pharmacyRole: null,
  verificationStatus: null,
  rejection: null,
  subtypes: [],
  permissions: [],
  rights: rightsOf("admin"),
  pinSetupRequired: false,
};

const complianceAccount: Account = {
  ...adminAccount,
  accountType: "staff",
  subtypes: ["compliance"],
  rights: rightsOf("compliance"),
  displayName: "Nia",
};

const application = {
  pharmacyId: "pharm-1",
  status: "pending_compliance",
  rejection: null,
  phone: "+919876543210",
  name: "Shree Medicals",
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
  pharmacyType: "Retail",
  gstin: "•••• F1Z5",
  pan: "•••• 234F",
  drugLicenceNo: "DL-1",
  fssaiNo: "•••• 6677",
  tradeLicenceNo: "TL-1",
  enableTds: false,
  enableTcs: false,
  pharmacistName: "A. Rao",
  invoicePrefix: "SHREE",
  terms: null,
  acceptOnlineOrders: false,
  selfOrderKiosk: false,
  eInvoicing: false,
  looseSelling: false,
  lowStockAlerts: true,
  submittedAt: "2026-11-11T10:00:00Z",
  documents: [
    { slot: "gst", contentType: "image/jpeg", url: "/pharmacies/pharm-1/documents/gst" },
    { slot: "pan", contentType: "application/pdf", url: "/pharmacies/pharm-1/documents/pan" },
  ],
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

function renderDetail(
  account: Account,
  body: unknown = application,
  owner?: unknown,
  { entry = "", waiting = [] as string[] } = {},
) {
  const session: Session = {
    accessToken: "access",
    refreshToken: "refresh",
    expiresIn: 900,
    account,
  };
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  const posts: { url: string; body: string }[] = [];
  const lists: string[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo) => {
      const url = requestUrl(input);
      if (url.includes("-decision")) {
        posts.push({ url, body: typeof input === "string" ? "" : await input.text() });
        return json({ pharmacyId: "pharm-1", status: "pending_admin" });
      }
      if (url.includes("/pharmacy-applications") && !url.includes("/pharmacy-applications/")) {
        lists.push(url);
        const applications = waiting.map((pharmacyId) => ({ ...application, pharmacyId }));
        return json({ applications, page: 1, size: 25, total: applications.length });
      }
      if (url.includes("status=pending_")) return json([]);
      if (url.endsWith("/pharmacy-owners/pharm-1/number"))
        return json({ value: "29ABCDE1234F1Z5" });
      if (url.includes("/documents/gst")) {
        return json({ detail: "Document was not found" }, 404);
      }
      if (url.includes("/documents/pan")) {
        const headers = input instanceof Request ? input.headers : new Headers();
        expect(headers.get("authorization")).toBe("Bearer access");
        return new Response(new Uint8Array([1, 2, 3]), {
          headers: { "content-type": "application/pdf" },
        });
      }
      if (url.includes("/pharmacy-applications/pharm-1")) return json(body);
      if (url.includes("/pharmacy-applications/pharm-2")) {
        return json({ ...application, pharmacyId: "pharm-2", name: "Next Medicals" });
      }
      if (owner && url.includes("/pharmacy-owners/pharm-1")) return json(owner);
      return json({ detail: "Not found" }, 404);
    }),
  );
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[`/reviews/pharm-1${entry}`]}>
        <Routes>
          <Route path="/reviews" element={<ReviewsPage />} />
          <Route path="/reviews/:pharmacyId" element={<ReviewDetailPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
  return Object.assign(posts, { lists });
}

const documentsTab = () => fireEvent.click(screen.getByRole("link", { name: "Documents" }));
const openDialog = async () => within(await screen.findByRole("dialog"));
const confirm = async (name: string) =>
  fireEvent.click((await openDialog()).getByRole("button", { name }));
const comment = (value: string) =>
  fireEvent.change(screen.getByRole("textbox", { name: "Rejection comment" }), {
    target: { value },
  });

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("ReviewDetailPage", () => {
  it("shows the submitted fields and the first file", async () => {
    renderDetail(adminAccount);
    expect(await screen.findByRole("heading", { name: "Shree Medicals" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Show GSTIN" }));
    const dialog = within(await screen.findByRole("dialog", { name: "Show GSTIN?" }));
    fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "Register check" } });
    fireEvent.click(dialog.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("29ABCDE1234F1Z5")).toBeTruthy();
    expect(screen.getByText("Retail Pharmacy")).toBeTruthy();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    documentsTab();
    expect(await screen.findByText("Document was not found")).toBeTruthy();
  });

  it("lets compliance read a final review without deciding", async () => {
    renderDetail(complianceAccount, { ...application, status: "pending_admin" });
    expect(await screen.findByRole("heading", { name: "Shree Medicals" })).toBeTruthy();
    expect(screen.getByText("Final review is with admin.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Approve" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Reject" })).toBeNull();
  });

  it("posts the compliance decision and returns to the list", async () => {
    const posts = renderDetail(adminAccount);
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    expect(await screen.findByRole("dialog", { name: "Approve this application?" })).toBeTruthy();
    expect(posts).toHaveLength(0);
    await confirm("Go back");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(posts).toHaveLength(0);
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    await confirm("Approve application");
    expect(await screen.findByText("No applications are waiting for review.")).toBeTruthy();
    expect(screen.getByText("Shree Medicals moved to the final review.")).toBeTruthy();
    expect(posts).toHaveLength(1);
    expect(posts[0]?.url).toContain("compliance-decision");
    expect(JSON.parse(posts[0]?.body ?? "{}")).toEqual({ decision: "approve" });
  });

  it("posts the admin decision from final review", async () => {
    const posts = renderDetail(adminAccount, { ...application, status: "pending_admin" });
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    await confirm("Approve application");
    expect(await screen.findByText("No applications are waiting for review.")).toBeTruthy();
    expect(screen.getByText("Shree Medicals is approved.")).toBeTruthy();
    expect(posts[0]?.url).toContain("admin-decision");
    expect(JSON.parse(posts[0]?.body ?? "{}")).toEqual({ decision: "approve" });
  });

  // 04 rule 3
  it("opens the next item of the stage that the role decides", async () => {
    const posts = renderDetail(complianceAccount, application, undefined, {
      waiting: ["pharm-1", "pharm-2"],
    });
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    await confirm("Approve application");
    expect(await screen.findByRole("heading", { name: "Next Medicals" })).toBeTruthy();
    expect(screen.getByText(/This is the next one\./)).toBeTruthy();
    expect(posts.lists.some((url) => url.includes("size=2&status=pending_compliance"))).toBe(true);
  });

  it("does not reject until a comment is entered", async () => {
    const posts = renderDetail(adminAccount);
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    expect(await screen.findByRole("dialog", { name: "Reject this application?" })).toBeTruthy();
    expect(screen.getByRole("textbox").getAttribute("maxlength")).toBe("2000");
    await confirm("Reject application");
    expect(screen.getByText("Write the rejection comment first.")).toBeTruthy();
    await confirm("Go back");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(posts).toHaveLength(0);
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    await screen.findByRole("dialog");
    comment("Missing seal");
    await confirm("Reject application");
    expect(await screen.findByText("No applications are waiting for review.")).toBeTruthy();
    expect(screen.getByText("Shree Medicals is rejected.")).toBeTruthy();
    expect(JSON.parse(posts[0]?.body ?? "{}")).toEqual({
      decision: "reject",
      comment: "Missing seal",
    });
    expect(posts[0]?.url).toContain("compliance-decision");
  });

  it("warns that a rejection takes a live shop offline", async () => {
    const posts = renderDetail(adminAccount, application, { ...application, status: "approved" });
    expect(await screen.findByText("This shop is live")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect((await openDialog()).getByText(/^This takes the live shop offline\./)).toBeTruthy();
    comment("Wrong licence");
    await confirm("Reject application");
    expect(await screen.findByText("No applications are waiting for review.")).toBeTruthy();
    expect(posts).toHaveLength(1);
  });

  it("shows no recheck notice for a shop that is not waiting", async () => {
    const approved = { ...application, status: "approved", submittedAt: null };
    renderDetail(adminAccount, approved, approved);
    expect(await screen.findByRole("heading", { name: "Shree Medicals" })).toBeTruthy();
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(screen.queryByText("This shop is live")).toBeNull();
  });

  it("does not call a first application live", async () => {
    renderDetail(adminAccount, application, { ...application, status: "pending_compliance" });
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    expect(
      await screen.findByText("The owner can update the application and submit it again."),
    ).toBeTruthy();
    expect(screen.queryByText("This shop is live")).toBeNull();
  });

  it("warns about a live shop when the shop state cannot be read", async () => {
    renderDetail(adminAccount);
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    expect(screen.getByText(/^If this shop is live, this takes it offline\./)).toBeTruthy();
  });

  it("shows the problem detail when a file cannot be read", async () => {
    renderDetail(adminAccount, {
      ...application,
      documents: [
        {
          slot: "gst",
          contentType: "image/jpeg",
          url: "/pharmacies/pharm-1/documents/gst",
        },
      ],
    });
    await screen.findByRole("heading", { name: "Shree Medicals" });
    documentsTab();
    expect(await screen.findByText("Document was not found")).toBeTruthy();
  });

  it("loads a stored file with the session bearer", async () => {
    renderDetail(adminAccount, application, undefined, { entry: "?tab=documents" });
    fireEvent.click(await screen.findByRole("button", { name: "PAN card" }));
    expect(await screen.findByTitle("PAN card")).toBeTruthy();
  });

  it("shows the load error when the application cannot be opened", async () => {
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
      vi.fn(async () => json({ detail: "Could not open this application" }, 500)),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/reviews/pharm-1"]}>
          <Routes>
            <Route path="/reviews/:pharmacyId" element={<ReviewDetailPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Could not open this application")).toBeTruthy();
  });

  it("waits until a pharmacy id is present", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <ReviewDetailPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading application")).toBeTruthy();
  });

  it("shows a load error, a blank name, and a failed decision", async () => {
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
    let decide = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("-decision")) {
          decide = true;
          return json({ detail: "Could not save this decision" }, 500);
        }
        if (decide) return json({ detail: "Could not open this application" }, 500);
        return json({ ...application, name: "  ", documents: null });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/reviews/pharm-1"]}>
          <Routes>
            <Route path="/reviews/:pharmacyId" element={<ReviewDetailPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    // The page has this title while it loads too, so the tab says that the record is there.
    await screen.findByRole("link", { name: "Documents" });
    expect(screen.getByRole("heading", { name: "Application" })).toBeTruthy();
    documentsTab();
    expect(screen.getByText("No documents were stored.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    await confirm("Approve application");
    expect(await screen.findByText("Could not save this decision")).toBeTruthy();
    await confirm("Go back");
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect((await openDialog()).queryByText("Could not save this decision")).toBeNull();
    comment("missing papers");
    await confirm("Reject application");
    expect(await screen.findByText("Could not save this decision")).toBeTruthy();
  });

  it("explains that a signed-out reader cannot review", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(application)),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/reviews/pharm-1"]}>
          <Routes>
            <Route path="/reviews/:pharmacyId" element={<ReviewDetailPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("This application is not waiting for review.")).toBeTruthy();
  });

  const email = {
    to: "o•••@shop.in",
    subject: "Your application was not approved",
    body: "Hello,\nMissing seal",
  };

  function preview(
    answer: (body: { decision: string; comment?: string }) => Response | Promise<Response>,
  ) {
    signInAs("admin");
    const calls = serve((url, request, body) => {
      if (url.pathname.endsWith("/decision-preview")) return answer(body as { decision: string });
      if (request.method === "GET" && url.pathname === "/pharmacy-applications/pharm-1") {
        return json(application);
      }
      return undefined;
    });
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/reviews/pharm-1"]}>
          <Routes>
            <Route path="/reviews/:pharmacyId" element={<ReviewDetailPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    return () => calls.filter(([line]) => line.includes("decision-preview")).map((call) => call[1]);
  }

  // 20 AC-1: the dialog shows the text that the server says will leave.
  it("shows the email of an approval and of the typed rejection", async () => {
    const asked = preview(({ decision }) =>
      json({ email: { ...email, subject: `Subject of ${decision}` } }),
    );
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    expect(await screen.findByText("Subject of approve")).toBeTruthy();
    expect(screen.getByText("To: o•••@shop.in")).toBeTruthy();
    expect(screen.getByText(/Missing seal/).textContent).toBe(email.body);
    await confirm("Go back");

    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    expect(await screen.findByText("Write the comment to see the email.")).toBeTruthy();
    expect(screen.getByText(/names of medicines or illnesses/)).toBeTruthy();
    comment("Missing");
    comment("Missing seal ");
    expect(await screen.findByText("Subject of reject")).toBeTruthy();
    expect(asked()).toEqual([
      { decision: "approve" },
      { decision: "reject", comment: "Missing seal" },
    ]);
    // While the person types on, the shown text is marked as old.
    comment("Missing seal and date");
    expect(screen.getByText("Subject of reject").parentElement!.getAttribute("aria-busy")).toBe(
      "true",
    );
  });

  it("warns when nobody gets the email", async () => {
    preview(() => json({ email: { ...email, to: null } }));
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    expect(await screen.findByText(/has no email address.*Call the owner/)).toBeTruthy();
  });

  it("says when no email goes out", async () => {
    preview(() => json({ email: null }));
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    expect(await screen.findByText("No email goes out at this step.")).toBeTruthy();
  });

  it("offers another try when the preview cannot load, and still lets decide", async () => {
    let fail = true;
    preview(() => (fail ? json({ detail: "Not waiting" }, 409) : json({ email })));
    fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    expect(
      await screen.findByText(
        /The email preview could not load\. Not waiting You can still decide/,
      ),
    ).toBeTruthy();
    expect((await openDialog()).getByRole("button", { name: "Approve application" })).toBeTruthy();
    fail = false;
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText(email.subject)).toBeTruthy();
  });

  // Review I5: the same question has another answer at the next stage.
  it("never shows the email of an earlier stage in a reopened dialog", async () => {
    const answers: ((response: Response) => void)[] = [];
    preview(() => new Promise<Response>((done) => void answers.push(done)));
    const approve = async () =>
      fireEvent.click(await screen.findByRole("button", { name: "Approve" }));
    await approve();
    const region = within(
      await screen.findByRole("region", { name: "The pharmacy gets this email" }),
    );
    expect(region.getByRole("status").textContent).toBe("Loading the email");
    await vi.waitFor(() => expect(answers).toHaveLength(1));
    answers[0]!(json({ email: { ...email, subject: "Application moved on" } }));
    expect(await screen.findByText("Application moved on")).toBeTruthy();
    expect(region.getByRole("status").textContent).toBe("The preview is ready");
    await confirm("Go back");

    await approve();
    expect(screen.queryByText("Application moved on")).toBeNull();
    await vi.waitFor(() => expect(answers).toHaveLength(2));
    answers[1]!(json({ detail: "The server is busy." }, 503));
    expect(await screen.findByText(/could not load\. The server is busy\./)).toBeTruthy();
    expect(screen.queryByText("Application moved on")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(screen.getByRole("button", { name: "Trying again" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Approve application" })).toBeTruthy();
  });

  it("takes the text of the comment before away when the new preview fails", async () => {
    preview(({ comment }) =>
      comment === "Missing seal" ? json({ email }) : json({ detail: "The server is busy." }, 503),
    );
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    await screen.findByText("Write the comment to see the email.");
    comment("Missing seal");
    expect(await screen.findByText(email.subject)).toBeTruthy();
    comment("Missing date");
    expect(await screen.findByText(/could not load/)).toBeTruthy();
    expect(screen.queryByText(email.subject)).toBeNull();
  });

  // Re-review N1: an empty comment is no question, so it has no answer.
  it("never says that no email goes out while the comment is typed", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const asked = preview(() => json({ email }));
      fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
      const region = within(
        await screen.findByRole("region", { name: "The pharmacy gets this email" }),
      );
      expect(region.getByRole("status").textContent).toBe("");
      // Typing that never pauses for 400 ms.
      for (const text of ["M", "Mi", "Mis", "Miss", "Missing", "Missing seal"]) {
        comment(text);
        await act(() => vi.advanceTimersByTimeAsync(300));
        expect(region.getByRole("status").textContent, text).toBe("Loading the email");
        expect(screen.queryByText("No email goes out at this step.")).toBeNull();
      }
      expect(asked()).toEqual([]);
      await act(() => vi.advanceTimersByTimeAsync(100));
      expect(await screen.findByText(email.subject)).toBeTruthy();
      expect(region.getByRole("status").textContent).toBe("The preview is ready");

      // Emptied and typed again: the older text is marked, and it is not called ready.
      comment("");
      await act(() => vi.advanceTimersByTimeAsync(500));
      comment("Wrong seal");
      expect(region.getByRole("status").textContent).toBe("Loading the email");
      expect(screen.queryByText(email.subject)).toBeNull();
      expect(asked()).toHaveLength(1);
    } finally {
      vi.useRealTimers();
    }
  });
});
