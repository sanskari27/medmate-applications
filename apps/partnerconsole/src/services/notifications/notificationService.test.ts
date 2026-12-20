import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { injectStore } from "@/services/http";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import {
  clearAllNotifications,
  clearNotification,
  listNotifications,
  notificationStreamUrl,
  openNotificationStream,
} from "./notificationService";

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

const rotated: Session = { ...session, accessToken: "next-access", refreshToken: "next-refresh" };

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function authed() {
  const store = configureStore({ reducer: { auth: authReducer } });
  store.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(store);
  return store;
}

function streamResponse(body: string, status = 200) {
  const encoder = new TextEncoder();
  return new Response(
    new ReadableStream({
      start(controller) {
        controller.enqueue(encoder.encode(body));
        controller.close();
      },
    }),
    { status, headers: { "content-type": "text/event-stream" } },
  );
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("notification service", () => {
  it("lists and clears notices", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (init?.method === "DELETE") return json({ success: true, data: null });
        if (url.includes("/pharmacy/notifications")) {
          return json({ success: true, data: { notifications: [] } });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    authed();
    await expect(listNotifications()).resolves.toEqual({ notifications: [] });
    await expect(clearNotification("n1")).resolves.toBeNull();
    await expect(clearAllNotifications()).resolves.toBeNull();
    expect(notificationStreamUrl()).toContain("/pharmacy/notifications/stream");
  });

  it("reads sse events and refreshes a rejected stream", async () => {
    const seen: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        const headers = new Headers(init?.headers);
        seen.push(`${url} ${headers.get("Authorization")}`);
        if (url.includes("/auth/refresh")) return json(rotated);
        if (url.includes("/stream") && headers.get("Authorization") === "Bearer access") {
          return new Response("no", { status: 401 });
        }
        if (url.includes("/stream")) {
          return streamResponse(
            ': ready\n\ndata: {"type":"notification.created","notification":{"id":"n1"}}\n\ndata: {"type":"other"}\n\n',
          );
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    authed();
    const events: string[] = [];
    await openNotificationStream(
      "access",
      (event) => {
        events.push(event.type);
      },
      new AbortController().signal,
    );
    expect(events).toEqual(["notification.created"]);
    expect(seen.some((row) => row.includes("next-access"))).toBe(true);
  });

  it("fails when the stream cannot be opened", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (String(input).includes("/auth/refresh")) return json(null);
        return new Response("no", { status: 401 });
      }),
    );
    authed();
    await expect(
      openNotificationStream("access", () => undefined, new AbortController().signal),
    ).rejects.toThrow("Could not open notifications");

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("no", { status: 500 })),
    );
    await expect(
      openNotificationStream("access", () => undefined, new AbortController().signal),
    ).rejects.toThrow("Could not open notifications");

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(null, { status: 200 })),
    );
    await expect(
      openNotificationStream("access", () => undefined, new AbortController().signal),
    ).rejects.toThrow("Could not open notifications");
  });

  it("stops reading when the signal aborts", async () => {
    const abort = new AbortController();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        abort.abort();
        return streamResponse('data: {"type":"notification.cleared","ids":["n1"],"all":false}\n\n');
      }),
    );
    authed();
    await openNotificationStream("access", () => undefined, abort.signal);
  });

  it("retries with the original token when refresh leaves no access token", async () => {
    let streams = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/auth/refresh")) {
          injectStore({
            getState: () => ({ auth: { session: null } }),
            dispatch: () => undefined,
          });
          return json(rotated);
        }
        streams += 1;
        if (streams === 1) return new Response("no", { status: 401 });
        return streamResponse("");
      }),
    );
    authed();
    await openNotificationStream("access", () => undefined, new AbortController().signal);
  });
});
