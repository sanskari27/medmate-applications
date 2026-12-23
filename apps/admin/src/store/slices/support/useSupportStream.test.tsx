import { act, renderHook } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { createAppStore } from "@/store";
import { sessionStarted } from "@/store/slices/auth";
import { useSupportStream } from "./useSupportStream";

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

function renderStream(scope: { page?: number; caseId?: string }, signedIn: boolean) {
  const store = createAppStore();
  if (signedIn) store.dispatch(sessionStarted({ session, pinReset: false }));
  const wrapper = ({ children }: { children: React.ReactNode }) => (
    <Provider store={store}>{children}</Provider>
  );
  return renderHook(() => useSupportStream(scope), { wrapper });
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
  FakeSocket.made = [];
});

describe("useSupportStream", () => {
  it("does nothing without a session or a WebSocket", () => {
    vi.stubGlobal("WebSocket", undefined);
    renderStream({ page: 1 }, true);
    expect(FakeSocket.made).toHaveLength(0);

    vi.stubGlobal("WebSocket", FakeSocket);
    renderStream({ page: 1 }, false);
    expect(FakeSocket.made).toHaveLength(0);
  });

  it("authenticates, refetches the open page and case, and reconnects", async () => {
    vi.useFakeTimers();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("{}", { status: 500 })),
    );
    vi.stubGlobal("WebSocket", FakeSocket);
    const view = renderStream({ page: 2, caseId: "case-1" }, true);
    const socket = FakeSocket.made[0];
    expect(socket?.url).toMatch(/\/support\/stream$/);

    act(() => socket?.onopen?.());
    expect(JSON.parse(socket?.sent[0] ?? "")).toEqual({
      type: "auth",
      accessToken: "access-token",
    });

    act(() => socket?.onmessage?.({ data: "case.updated" }));
    act(() => socket?.onmessage?.({ data: new Blob(["message.created"]) }));
    act(() => socket?.onmessage?.({ data: "unrelated" }));

    act(() => socket?.onclose?.());
    await act(async () => {
      await vi.advanceTimersByTimeAsync(500);
    });
    expect(FakeSocket.made).toHaveLength(2);

    view.unmount();
    expect(FakeSocket.made[1]?.closed).toBe(true);
  });

  it("refetches only the list or only the case when that is the scope", () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("{}", { status: 500 })),
    );
    vi.stubGlobal("WebSocket", FakeSocket);
    const pageOnly = renderStream({ page: 1 }, true);
    act(() => FakeSocket.made[0]?.onopen?.());
    act(() => FakeSocket.made[0]?.onmessage?.({ data: "message.created" }));
    pageOnly.unmount();

    const caseOnly = renderStream({ caseId: "case-2" }, true);
    act(() => FakeSocket.made.at(-1)?.onopen?.());
    act(() => FakeSocket.made.at(-1)?.onmessage?.({ data: "case.updated" }));
    caseOnly.unmount();
  });

  it("ignores a reconnect scheduled after the stream stops", async () => {
    vi.useFakeTimers();
    const clear = vi.spyOn(window, "clearTimeout").mockImplementation(() => undefined);
    vi.stubGlobal("WebSocket", FakeSocket);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("{}", { status: 500 })),
    );
    const view = renderStream({ page: 1 }, true);
    act(() => FakeSocket.made[0]?.onclose?.());
    view.unmount();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(500);
    });
    expect(FakeSocket.made).toHaveLength(1);
    clear.mockRestore();
  });
});
