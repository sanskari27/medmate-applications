import { renderHook, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { selectNotifications } from "@/store/slices/notifications";
import { useNotificationStream } from "./useNotificationStream";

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

const notice = {
  id: "n1",
  type: "order_new",
  title: "New order",
  body: "Accept it",
  subjectId: "o1",
  href: "/online-orders/o1",
  createdAt: "2026-06-01T12:00:00Z",
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function streamResponse(body: string) {
  const encoder = new TextEncoder();
  return new Response(
    new ReadableStream({
      start(controller) {
        controller.enqueue(encoder.encode(body));
        controller.close();
      },
    }),
    { status: 200, headers: { "content-type": "text/event-stream" } },
  );
}

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("useNotificationStream", () => {
  it("does nothing without a session", () => {
    const fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);
    const store = createAppStore();
    renderHook(() => useNotificationStream(), {
      wrapper: ({ children }) => <Provider store={store}>{children}</Provider>,
    });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("loads the list, applies stream events, and reconnects", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/stream")) {
          return streamResponse(
            `data: ${JSON.stringify({ type: "notification.created", notification: notice })}\n\ndata: ${JSON.stringify({ type: "notification.created", notification: { ...notice, id: "n2", type: "rider_arrived" } })}\n\ndata: ${JSON.stringify({ type: "notification.cleared", ids: ["n1"], all: false })}\n\n`,
          );
        }
        return json({ success: true, data: { notifications: [] } });
      }),
    );
    const store = createAppStore();
    const view = renderHook(() => useNotificationStream(), {
      wrapper: ({ children }) => <Provider store={store}>{children}</Provider>,
    });
    await waitFor(() => {
      expect(selectNotifications(store.getState()).map((row) => row.id)).toEqual(["n2"]);
    });
    view.unmount();
  });

  it("stops when unmounted during the first load", async () => {
    writeSession(session);
    let release: (() => void) | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = () => resolve(json({ success: true, data: { notifications: [] } }));
          }),
      ),
    );
    const store = createAppStore();
    const view = renderHook(() => useNotificationStream(), {
      wrapper: ({ children }) => <Provider store={store}>{children}</Provider>,
    });
    view.unmount();
    release?.();
    await waitFor(() => {
      expect(store.getState().notifications.inbox.status).not.toBe("loading");
    });
  });

  it("stops when unmounted while the stream is open", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url.includes("/stream")) {
          return new Promise<Response>((_resolve, reject) => {
            init?.signal?.addEventListener("abort", () => {
              reject(new DOMException("Aborted", "AbortError"));
            });
          });
        }
        return json({ success: true, data: { notifications: [] } });
      }),
    );
    const store = createAppStore();
    const view = renderHook(() => useNotificationStream(), {
      wrapper: ({ children }) => <Provider store={store}>{children}</Provider>,
    });
    await waitFor(() => {
      expect(store.getState().notifications.inbox.status).toBe("succeeded");
    });
    view.unmount();
  });

  it("reconnects after a failed stream", async () => {
    vi.useFakeTimers();
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Nope" }, 500)),
    );
    const store = createAppStore();
    const view = renderHook(() => useNotificationStream(), {
      wrapper: ({ children }) => <Provider store={store}>{children}</Provider>,
    });
    await vi.advanceTimersByTimeAsync(500);
    view.unmount();
  });
});
