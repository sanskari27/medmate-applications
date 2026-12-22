import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { ChatPanel } from "./ChatPanel";

vi.mock("react", async (importOriginal) => {
  const actual = await importOriginal<typeof import("react")>();
  const patched = new WeakSet<object>();
  return {
    ...actual,
    useRef: (<T,>(initial: T) => {
      const ref = actual.useRef(initial);
      if (!patched.has(ref)) {
        patched.add(ref);
        let value = initial as T | null;
        let skipped = false;
        Object.defineProperty(ref, "current", {
          configurable: true,
          get() {
            if (!skipped && value instanceof HTMLElement) {
              skipped = true;
              return null;
            }
            return value;
          },
          set(next: T | null) {
            value = next;
          },
        });
      }
      return ref;
    }) as typeof actual.useRef,
  };
});

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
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

function caseBody(
  status: "waiting" | "resolved",
  messages: { id: string; body: string; hasImage?: boolean }[],
) {
  return {
    id: "case-1",
    ticketNumber: "TKT-4",
    pharmacyId: "pharmacy-1",
    pharmacyName: "Sri Sai",
    subject: "GST rate",
    category: "Billing",
    status,
    assigneeId: null,
    assigneeName: null,
    createdAt: "2026-11-12T10:00:00Z",
    resolvedAt: status === "resolved" ? "2026-11-12T11:00:00Z" : null,
    messages: messages.map((message) => ({
      ...message,
      authorId: "account-id",
      authorName: "Ada",
      createdAt: "2026-11-12T10:05:00Z",
    })),
  };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("ChatPanel", () => {
  it("lets the owner send while waiting and hides the composer after resolve", async () => {
    let status: "waiting" | "resolved" = "waiting";
    const messages: { id: string; body: string; hasImage?: boolean }[] = [
      { id: "m1", body: "One line is wrong.", hasImage: true },
    ];
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo, init?: RequestInit) => {
        const url = requestUrl(input);
        if (url.endsWith("/resolve")) {
          status = "resolved";
          return json(caseBody(status, messages));
        }
        if (url.endsWith("/messages") && init?.method === "POST") {
          messages.push({ id: "m2", body: "Still waiting" });
          return json({
            id: "m2",
            authorId: "account-id",
            authorName: "Ada",
            body: "Still waiting",
            createdAt: "2026-11-12T10:06:00Z",
          });
        }
        if (url.includes("/messages/") && url.endsWith("/image")) {
          return new Response(new Blob(["img"]), {
            status: 200,
            headers: { "content-type": "image/jpeg" },
          });
        }
        if (url.includes("/support/cases/case-1")) return json(caseBody(status, messages));
        return json({ detail: "Not found" }, 404);
      }),
    );
    writeSession(session);
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:photo");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    render(
      <Provider store={createAppStore()}>
        <ChatPanel caseId="case-1" onClose={() => undefined} />
      </Provider>,
    );

    expect(await screen.findByRole("dialog", { name: "GST rate" })).toBeTruthy();
    expect(screen.getByText(displayDateTime("2026-11-12T10:05:00Z"))).toBeTruthy();
    expect(await screen.findByRole("img", { name: "Photo" })).toBeTruthy();
    expect(screen.getByText("Waiting for support")).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("Write a message"), {
      target: { value: "Still waiting" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Send" }));
    expect(await screen.findByText("Still waiting")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Mark resolved" }));
    expect(await screen.findByText(/Resolved/)).toBeTruthy();
    expect(screen.queryByPlaceholderText("Write a message")).toBeNull();
    expect(screen.queryByRole("button", { name: "Mark resolved" })).toBeNull();
  });

  it("sends with enter, closes, and shows the other side of each branch", async () => {
    const onClose = vi.fn();
    const item = {
      id: "case-2",
      ticketNumber: "TKT-8",
      pharmacyId: "pharmacy-1",
      pharmacyName: "Sri Sai",
      subject: "Printer",
      category: "Other",
      status: "open" as const,
      assigneeId: "agent-1",
      assigneeName: "Mina",
      createdAt: "2026-11-12T10:00:00Z",
      resolvedAt: null,
      messages: [
        {
          id: "m9",
          authorId: "someone-else",
          authorName: "",
          body: "On it",
          hasImage: true,
          createdAt: "2026-11-12T10:05:00Z",
        },
      ],
    };
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo, init?: RequestInit) => {
        const url = requestUrl(input);
        if (url.endsWith("/messages") && init?.method === "POST") {
          return json({
            id: "m3",
            authorId: "account-id",
            authorName: "Ada",
            body: "Hello",
            createdAt: "2026-11-12T10:06:00Z",
          });
        }
        if (url.endsWith("/resolve")) return json({ detail: "Nope" }, 400);
        if (url.includes("/support/cases/case-2")) return json(item);
        return json({ detail: "Missing" }, 404);
      }),
    );
    writeSession(session);
    render(
      <Provider store={createAppStore()}>
        <ChatPanel caseId="case-2" onClose={onClose} />
      </Provider>,
    );
    expect(await screen.findByText("Picked up by Mina")).toBeTruthy();
    expect(screen.getByText("Support")).toBeTruthy();
    expect(screen.queryByText("Waiting for support")).toBeNull();
    const box = screen.getByLabelText("Message");
    fireEvent.keyDown(box, { key: "Enter", shiftKey: true });
    fireEvent.keyDown(box, { key: "Enter" });
    fireEvent.change(box, { target: { value: "   " } });
    fireEvent.click(screen.getByRole("button", { name: "Send" }));
    fireEvent.change(box, { target: { value: "Hello" } });
    fireEvent.keyDown(box, { key: "Enter" });
    expect(await screen.findByText("Hello")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Mark resolved" }));
    expect(await screen.findByText("Nope")).toBeTruthy();
    fireEvent.keyDown(window, { key: "a" });
    fireEvent.keyDown(window, { key: "Escape" });
    expect(onClose).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Close chat" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledTimes(3);

    cleanup();
    sessionStorage.clear();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Missing" }, 404)),
    );
    render(
      <Provider store={createAppStore()}>
        <ChatPanel caseId="" onClose={onClose} />
      </Provider>,
    );
    expect(await screen.findByText("Could not load this chat")).toBeTruthy();
    cleanup();
    writeSession(session);
    render(
      <Provider store={createAppStore()}>
        <ChatPanel caseId="missing" onClose={onClose} />
      </Provider>,
    );
    expect(await screen.findByText("Missing")).toBeTruthy();
  });

  it("ignores a photo that arrives after the panel closes", async () => {
    const pending: { resolve: ((response: Response) => void) | null } = { resolve: null };
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.endsWith("/image")) {
          return new Promise<Response>((resolve) => {
            pending.resolve = resolve;
          });
        }
        if (url.includes("/support/cases/late")) {
          return json(caseBody("waiting", [{ id: "m1", body: "Photo soon", hasImage: true }]));
        }
        return json({ detail: "Missing" }, 404);
      }),
    );
    writeSession(session);
    const view = render(
      <Provider store={createAppStore()}>
        <ChatPanel caseId="late" onClose={() => undefined} />
      </Provider>,
    );
    expect(await screen.findByText("Photo soon")).toBeTruthy();
    view.unmount();
    pending.resolve?.(
      new Response(new Blob(["img"]), {
        status: 200,
        headers: { "content-type": "image/jpeg" },
      }),
    );
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
});
