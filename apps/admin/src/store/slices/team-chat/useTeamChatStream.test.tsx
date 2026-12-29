import { act, renderHook } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { createAppStore } from "@/store";
import { sessionStarted } from "@/store/slices/auth";
import { useTeamChatStream } from "./useTeamChatStream";

class FakeSocket {
  static made: FakeSocket[] = [];
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: unknown }) => void) | null = null;
  onclose: (() => void) | null = null;
  sent: string[] = [];
  closed = false;
  constructor(readonly url: string) {
    FakeSocket.made.push(this);
  }
  send(body: string) {
    this.sent.push(body);
  }
  close() {
    this.closed = true;
    this.onclose?.();
  }
}

const session: Session = {
  accessToken: "access-token",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "admin",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function renderStream(onEvent: (event: { type: string }) => void, signedIn: boolean) {
  const store = createAppStore();
  if (signedIn) store.dispatch(sessionStarted({ session, pinReset: false }));
  const wrapper = ({ children }: { children: React.ReactNode }) => (
    <Provider store={store}>{children}</Provider>
  );
  return renderHook(() => useTeamChatStream(onEvent), { wrapper });
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
  FakeSocket.made = [];
});

describe("useTeamChatStream", () => {
  it("does nothing without a session or a WebSocket", () => {
    vi.stubGlobal("WebSocket", undefined);
    renderStream(vi.fn(), true);
    expect(FakeSocket.made).toHaveLength(0);
    vi.stubGlobal("WebSocket", FakeSocket);
    renderStream(vi.fn(), false);
    expect(FakeSocket.made).toHaveLength(0);
  });

  it("authenticates, tells the page about updates, and reconnects", async () => {
    vi.useFakeTimers();
    vi.stubGlobal("WebSocket", FakeSocket);
    const update = vi.fn();
    const view = renderStream(update, true);
    const socket = FakeSocket.made[0];
    expect(socket?.url).toMatch(/\/team-chat\/stream$/);
    act(() => socket?.onopen?.());
    expect(JSON.parse(socket?.sent[0] ?? "")).toEqual({
      type: "auth",
      accessToken: "access-token",
    });
    act(() => socket?.onmessage?.({ data: "not-json" }));
    act(() => socket?.onmessage?.({ data: "" }));
    act(() => socket?.onmessage?.({ data: new Blob(["{}"]) }));
    act(() => socket?.onmessage?.({ data: "{}" }));
    act(() => socket?.onmessage?.({ data: '{"type":"message.created"}' }));
    expect(update).toHaveBeenCalledTimes(1);
    act(() => socket?.onclose?.());
    await act(async () => {
      await vi.advanceTimersByTimeAsync(500);
    });
    expect(FakeSocket.made).toHaveLength(2);
    view.unmount();
    expect(FakeSocket.made[1]?.closed).toBe(true);
  });

  it("ignores a reconnect scheduled after the stream stops", async () => {
    vi.useFakeTimers();
    const clear = vi.spyOn(window, "clearTimeout").mockImplementation(() => undefined);
    vi.stubGlobal("WebSocket", FakeSocket);
    const view = renderStream(vi.fn(), true);
    act(() => FakeSocket.made[0]?.onclose?.());
    view.unmount();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(500);
    });
    expect(FakeSocket.made).toHaveLength(1);
    clear.mockRestore();
  });
});
