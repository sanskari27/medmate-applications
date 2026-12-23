import { renderHook } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { loadCase, loadCases } from "@/store/slices/support/supportThunks";
import { useSupportStream } from "./useSupportStream";

class Socket {
  static all: Socket[] = [];
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: unknown }) => void) | null = null;
  onclose: (() => void) | null = null;
  sent: string[] = [];
  constructor(public url: string) {
    Socket.all.push(this);
  }
  send(body: string) {
    this.sent.push(body);
  }
  close() {}
}

const session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy" as const,
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: "owner" as const,
    verificationStatus: "approved" as const,
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function renderStream() {
  const store = createAppStore();
  const rendered = renderHook(() => useSupportStream(), {
    wrapper: ({ children }) => <Provider store={store}>{children}</Provider>,
  });
  return { store, ...rendered };
}

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  Socket.all = [];
});

describe("useSupportStream", () => {
  it("does nothing without a session or a websocket", () => {
    sessionStorage.clear();
    vi.stubGlobal("WebSocket", Socket);
    renderStream();
    expect(Socket.all).toHaveLength(0);

    writeSession(session);
    vi.stubGlobal("WebSocket", undefined);
    renderStream();
    expect(Socket.all).toHaveLength(0);
  });

  it("authenticates, reloads chats, and reconnects until unmounted", async () => {
    vi.useFakeTimers();
    vi.stubGlobal("WebSocket", Socket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("{}", { status: 400 })),
    );
    writeSession(session);
    const view = renderStream();
    const socket = Socket.all[0];
    expect(socket?.url.endsWith("/support/stream")).toBe(true);
    socket?.onopen?.();
    expect(JSON.parse(socket!.sent[0])).toEqual({ type: "auth", accessToken: "access" });
    socket?.onmessage?.({ data: new Blob() });
    socket?.onmessage?.({ data: "ping" });
    socket?.onmessage?.({ data: "case.updated" });

    await view.store.dispatch(loadCases({ page: 1, size: 20 }));
    await view.store.dispatch(loadCase("case-1"));
    socket?.onmessage?.({ data: "message.created" });

    socket?.onclose?.();
    view.unmount();
    await vi.advanceTimersByTimeAsync(500);
    Socket.all.at(-1)?.onclose?.();
  });

  it("waits longer each time the server closes the socket without sending anything", async () => {
    vi.useFakeTimers();
    vi.stubGlobal("WebSocket", Socket);
    writeSession(session);
    renderStream();
    Socket.all[0]?.onopen?.();
    Socket.all[0]?.onclose?.();
    await vi.advanceTimersByTimeAsync(500);
    expect(Socket.all).toHaveLength(2);
    Socket.all[1]?.onopen?.();
    Socket.all[1]?.onclose?.();
    await vi.advanceTimersByTimeAsync(500);
    expect(Socket.all).toHaveLength(2);
    await vi.advanceTimersByTimeAsync(500);
    expect(Socket.all).toHaveLength(3);
  });
});
