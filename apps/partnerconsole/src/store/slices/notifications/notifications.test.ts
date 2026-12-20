import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import {
  inboxReset,
  noticeReceived,
  noticesCleared,
  notificationsReducer,
} from "./notificationsSlice";
import {
  clearAllNotificationsRequest,
  clearNotificationRequest,
  loadNotifications,
} from "./notificationsThunks";
import { selectNotificationCount, selectNotifications } from "./notificationsSelectors";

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

function store() {
  const next = configureStore({
    reducer: { auth: authReducer, notifications: notificationsReducer },
  });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("notifications slice", () => {
  it("loads, receives, and clears notices", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        if (init?.method === "DELETE") return json({ success: true, data: null });
        return json({ success: true, data: { notifications: [notice] } });
      }),
    );
    const next = store();
    await next.dispatch(loadNotifications());
    expect(selectNotifications(next.getState())).toEqual([notice]);
    expect(selectNotificationCount(next.getState())).toBe(1);

    next.dispatch(noticeReceived(notice));
    next.dispatch(noticeReceived({ ...notice, id: "n2", title: "Rider" }));
    expect(selectNotificationCount(next.getState())).toBe(2);

    next.dispatch(noticesCleared({ ids: ["n2"], all: false }));
    expect(selectNotifications(next.getState()).map((row) => row.id)).toEqual(["n1"]);

    await next.dispatch(clearNotificationRequest("n1"));
    expect(selectNotificationCount(next.getState())).toBe(0);

    await next.dispatch(loadNotifications());
    await next.dispatch(clearAllNotificationsRequest());
    expect(selectNotificationCount(next.getState())).toBe(0);

    next.dispatch(noticeReceived(notice));
    next.dispatch(noticesCleared({ ids: [], all: true }));
    expect(selectNotificationCount(next.getState())).toBe(0);
    next.dispatch(inboxReset());
    expect(next.getState().notifications.inbox.status).toBe("idle");
  });

  it("records a failed load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Nope" }, 400)),
    );
    const next = store();
    await next.dispatch(loadNotifications());
    expect(next.getState().notifications.inbox.status).toBe("failed");
    expect(
      selectNotifications({
        notifications: { inbox: { data: null, status: "idle", error: null } },
      }),
    ).toEqual([]);
    const empty = store();
    empty.dispatch(noticesCleared({ ids: ["n1"], all: false }));
    empty.dispatch(inboxReset());
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ success: true, data: null })),
    );
    await empty.dispatch(clearNotificationRequest("n1"));
    empty.dispatch(noticeReceived(notice));
    empty.dispatch(noticesCleared({ ids: ["n1"], all: false }));
    expect(selectNotificationCount(empty.getState())).toBe(0);
  });
});
