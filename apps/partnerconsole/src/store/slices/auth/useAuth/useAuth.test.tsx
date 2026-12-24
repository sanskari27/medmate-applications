import { act, renderHook } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { createAppStore } from "@/store";
import { sessionCleared, sessionStarted } from "../authSlice";
import { useAuthActions, useAuthState } from "./useAuth";

const account = {
  id: "account-id",
  accountType: "pharmacy",
  phone: "+919876543210",
  displayName: "Ada",
  pharmacyId: null,
  pharmacyRole: "owner",
  verificationStatus: "approved",
  rejection: null,
  subtypes: [],
  permissions: [],
  pinSetupRequired: false,
};

const session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account,
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

function hook() {
  sessionStorage.clear();
  const store = createAppStore();
  const rendered = renderHook(() => ({ state: useAuthState(), actions: useAuthActions() }), {
    wrapper: ({ children }) => <Provider store={store}>{children}</Provider>,
  });
  return { store, ...rendered };
}

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("useAuth", () => {
  it("starts signed out", () => {
    const { result } = hook();
    expect(result.current.state.session).toBeNull();
  });

  it("sends a code and reports a failed send", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ mode: "sms" })),
    );
    const sent = hook();
    await expect(sent.result.current.actions.sendCode("9876543210", "login")).resolves.toEqual({
      mode: "sms",
      error: null,
    });

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "down" }, 400)),
    );
    const failed = hook();
    await expect(failed.result.current.actions.sendCode("9876543210", "login")).resolves.toEqual({
      mode: null,
      error: "down",
    });
  });

  it("verifies a matching owner and a pin reset", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(session)),
    );
    const owner = hook();
    await expect(
      owner.result.current.actions.verifyCode("9876543210", "123456", "login", "owner"),
    ).resolves.toBeNull();
    expect(owner.store.getState().auth.session?.accessToken).toBe("access");

    const reset = hook();
    await expect(
      reset.result.current.actions.verifyCode("9876543210", "123456", "pin_reset", "owner"),
    ).resolves.toBeNull();
    expect(reset.store.getState().auth.pinReset).toBe(true);
  });

  it("rejects a role mismatch and still rejects when revoke fails", async () => {
    const staff = { ...session, account: { ...account, pharmacyRole: "staff" } };
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(staff)),
    );
    const mismatch = hook();
    await expect(
      mismatch.result.current.actions.verifyCode("9876543210", "123456", "login", "owner"),
    ).resolves.toMatch(/staff/i);
    expect(mismatch.store.getState().auth.session).toBeNull();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const path = String(input);
        if (path.includes("sign-out") || path.includes("logout") || path.includes("revoke")) {
          return json({ detail: "no" }, 400);
        }
        return json(staff);
      }),
    );
    const revokeFails = hook();
    await expect(
      revokeFails.result.current.actions.verifyCode("9876543210", "123456", "login", "owner"),
    ).resolves.toMatch(/staff/i);
  });

  it("returns the sign-in error when verification fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "bad code" }, 400)),
    );
    const failed = hook();
    await expect(
      failed.result.current.actions.verifyCode("9876543210", "000000", "login", "owner"),
    ).resolves.toBe("bad code");
  });

  it("signs in with a pin, rejects a mismatch, and reports a failed pin", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(session)),
    );
    const owner = hook();
    await expect(
      owner.result.current.actions.signInWithPin("9876543210", "1234", "owner"),
    ).resolves.toBeNull();

    const staff = { ...session, account: { ...account, pharmacyRole: "staff" } };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) =>
        String(input).includes("sign-out") ? json({ detail: "no" }, 400) : json(staff),
      ),
    );
    const mismatch = hook();
    await expect(
      mismatch.result.current.actions.signInWithPin("9876543210", "1234", "owner"),
    ).resolves.toMatch(/staff/i);

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "wrong pin" }, 400)),
    );
    const failed = hook();
    await expect(
      failed.result.current.actions.signInWithPin("9876543210", "0000", "owner"),
    ).resolves.toBe("wrong pin");
  });

  it("saves a pin with the current refresh token and reports a failed save", async () => {
    const bodies: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
        bodies.push(JSON.parse(String(init?.body)));
        return json(account);
      }),
    );
    const saved = hook();
    act(() => {
      saved.store.dispatch(sessionStarted({ session: session as Session, pinReset: false }));
    });
    await act(async () => {
      await expect(saved.result.current.actions.savePin("1234")).resolves.toBeNull();
    });
    expect(bodies).toEqual([{ pin: "1234", refreshToken: "refresh" }]);

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "weak" }, 400)),
    );
    const failed = hook();
    await expect(failed.result.current.actions.savePin("12")).resolves.toBe("weak");
  });

  it("signs out with a token, when revoke fails, and with no session", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(session)),
    );
    const signed = hook();
    await signed.result.current.actions.signInWithPin("9876543210", "1234", "owner");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({})),
    );
    await signed.result.current.actions.signOut();
    expect(signed.store.getState().auth.session).toBeNull();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(session)),
    );
    const revokeFails = hook();
    await revokeFails.result.current.actions.signInWithPin("9876543210", "1234", "owner");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "no" }, 400)),
    );
    await revokeFails.result.current.actions.signOut();
    expect(revokeFails.store.getState().auth.session).toBeNull();
    // Admin portal, task 6, fix round 1, web minor 11: the sign-in page says it.
    expect(revokeFails.store.getState().auth.signOutUnheard).toBe(true);

    const empty = hook();
    await empty.result.current.actions.signOut();
    expect(empty.store.getState().auth.session).toBeNull();
  });

  it("gives no warning when the server had ended the session already", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "no" }, 401)),
    );
    const { result, store } = hook();
    act(
      () => void store.dispatch(sessionStarted({ session: session as Session, pinReset: false })),
    );
    await act(() => result.current.actions.signOut());
    expect(store.getState().auth).toMatchObject({ session: null, signOutUnheard: false });
  });

  // Admin portal, task 6, fix round 1, web minor 12
  it("a late sign-out ends its own session, also after a refresh, and never the next one", async () => {
    let answer!: () => void;
    vi.stubGlobal(
      "fetch",
      vi.fn(() => new Promise<Response>((resolve) => (answer = () => resolve(json({}))))),
    );
    const { result, store } = hook();
    const first = session as Session;
    const next = { ...first, refreshToken: "next" };
    act(() => void store.dispatch(sessionStarted({ session: first, pinReset: false })));
    let leaving = result.current.actions.signOut();
    act(() => void store.dispatch(sessionStarted({ session: next, pinReset: false })));
    answer();
    await act(() => leaving);
    expect(store.getState().auth.session).toBeNull();

    act(() => void store.dispatch(sessionStarted({ session: first, pinReset: false })));
    leaving = result.current.actions.signOut();
    act(() => {
      store.dispatch(sessionCleared());
      store.dispatch(sessionStarted({ session: next, pinReset: false }));
    });
    answer();
    await act(() => leaving);
    expect(store.getState().auth.session).toEqual(next);
  });
});
