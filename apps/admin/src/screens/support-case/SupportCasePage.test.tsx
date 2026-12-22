import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Account, Session } from "@/libs/types";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { SupportCasePage } from "./SupportCasePage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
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
    pinSetupRequired: false,
  },
};

const detail = {
  id: "case-1",
  ticketNumber: "TKT-4",
  pharmacyId: "pharmacy-1",
  pharmacyName: "Sri Sai Medicals",
  subject: "GST rate",
  category: "Billing",
  status: "waiting",
  assigneeId: null,
  assigneeName: null,
  createdAt: "2026-11-12T10:00:00Z",
  resolvedAt: null,
  messages: [
    {
      id: "m1",
      authorId: "owner",
      authorName: "Ada",
      body: "One line is wrong.",
      createdAt: "2026-11-12T10:05:00Z",
    },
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

class Socket {
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: string }) => void) | null = null;
  onclose: (() => void) | null = null;
  constructor(public url: string) {}
  send() {}
  close() {
    this.onclose?.();
  }
}

function renderPage(account: Partial<Account> = {}) {
  writeSession({ ...session, account: { ...session.account, ...account } });
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/support/cases/case-1"]}>
        <Routes>
          <Route path="/support/cases/:caseId" element={<SupportCasePage />} />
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

describe("SupportCasePage", () => {
  it("keeps the transcript read-only for a platform admin", async () => {
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(detail)),
    );
    renderPage();
    expect(await screen.findByText("One line is wrong.")).toBeTruthy();
    expect(screen.getByText(displayDateTime("2026-11-12T10:05:00Z"))).toBeTruthy();
    expect(screen.getByText(/Unassigned/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Pick up" })).toBeNull();
    expect(screen.queryByPlaceholderText("Write a message")).toBeNull();
    expect(screen.queryByRole("button", { name: "Mark resolved" })).toBeNull();
  });

  it("lets support staff pick up, reply, and resolve", async () => {
    let status: "waiting" | "open" | "resolved" = "waiting";
    const messages = [...detail.messages];
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        const current = {
          ...detail,
          status,
          assigneeName: status === "waiting" ? null : "Nia",
          messages,
        };
        if (url.endsWith("/claim")) {
          status = "open";
          return json({ ...current, status, assigneeName: "Nia" });
        }
        if (url.endsWith("/resolve")) {
          status = "resolved";
          return json({ ...current, status, assigneeName: "Nia" });
        }
        if (url.endsWith("/messages")) {
          messages.push({
            id: "m2",
            authorId: "account-id",
            authorName: "Nia",
            body: "Looking now",
            createdAt: "2026-11-12T10:06:00Z",
          });
          return json(messages[messages.length - 1]);
        }
        return json(current);
      }),
    );
    renderPage({ accountType: "staff", subtypes: ["support"], displayName: "Nia" });
    fireEvent.click(await screen.findByRole("button", { name: "Pick up" }));
    expect(await screen.findByText(/Nia/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Pick up" })).toBeNull();
    fireEvent.change(screen.getByPlaceholderText("Write a message"), {
      target: { value: "Looking now" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Send" }));
    expect(await screen.findByText("Looking now")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Mark resolved" }));
    expect(await screen.findByText(/Resolved/)).toBeTruthy();
    expect(screen.queryByPlaceholderText("Write a message")).toBeNull();
  });

  it("waits when the route has no case id", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <SupportCasePage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Loading support")).toBeTruthy();
  });

  it("shows a missing case, a photo, and a failed reply", async () => {
    vi.stubGlobal("WebSocket", Socket);
    const withPhoto = {
      ...detail,
      messages: [
        {
          id: "m-photo",
          authorId: "owner",
          authorName: "",
          body: "See this",
          hasImage: true,
          createdAt: "2026-11-12T10:05:00Z",
        },
      ],
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/messages/") && url.endsWith("/image")) {
          return new Response(new Blob(["img"], { type: "image/jpeg" }), {
            status: 200,
            headers: { "content-type": "image/jpeg" },
          });
        }
        if (url.endsWith("/messages")) return json({ detail: "Could not update this case" }, 500);
        return json(withPhoto);
      }),
    );
    renderPage({ accountType: "staff", subtypes: ["support"] });
    expect(await screen.findByText("Support")).toBeTruthy();
    expect(screen.getByRole("img", { name: "Photo" })).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("Write a message"), {
      target: { value: "hello" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Send" }));
    expect(await screen.findByText("Could not update this case")).toBeTruthy();
  });

  it("skips a photo the server cannot open and one that arrives too late", async () => {
    vi.stubGlobal("WebSocket", Socket);
    const withPhoto = {
      ...detail,
      messages: [
        {
          id: "m-photo",
          authorId: "owner",
          authorName: "",
          body: "See this",
          hasImage: true,
          createdAt: "2026-11-12T10:05:00Z",
        },
      ],
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("/image")) return json({ detail: "no" }, 500);
        return json(withPhoto);
      }),
    );
    renderPage({ accountType: "staff", subtypes: ["support"] });
    expect(await screen.findByText("See this")).toBeTruthy();
    expect(screen.queryByRole("img", { name: "Photo" })).toBeNull();
    cleanup();

    let release: (response: Response) => void = () => {};
    const pending = new Promise<Response>((resolve) => {
      release = resolve;
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        if (requestUrl(input).includes("/image")) return pending;
        return json(withPhoto);
      }),
    );
    const view = renderPage({ accountType: "staff", subtypes: ["support"] });
    expect(await screen.findByText("See this")).toBeTruthy();
    view.unmount();
    release(
      new Response(new Blob(["img"], { type: "image/jpeg" }), {
        status: 200,
        headers: { "content-type": "image/jpeg" },
      }),
    );
    await act(async () => {
      await pending;
    });

    let rejectRelease: (response: Response) => void = () => {};
    const rejected = new Promise<Response>((resolve) => {
      rejectRelease = resolve;
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        if (requestUrl(input).includes("/image")) return rejected;
        return json(withPhoto);
      }),
    );
    const late = renderPage({ accountType: "staff", subtypes: ["support"] });
    expect(await screen.findByText("See this")).toBeTruthy();
    late.unmount();
    rejectRelease(json({ detail: "no" }, 500));
    await act(async () => {
      await rejected;
    });
  });

  it("shows the load error", async () => {
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load this case" }, 500)),
    );
    renderPage();
    expect(await screen.findByText("Could not load this case")).toBeTruthy();
  });

  it("renders a case that has no messages yet", async () => {
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ ...detail, messages: null, status: "open" })),
    );
    renderPage({ accountType: "staff", subtypes: ["support"] });
    expect(await screen.findByRole("heading", { name: "GST rate" })).toBeTruthy();
    expect(screen.queryByText("One line is wrong.")).toBeNull();
  });
});
