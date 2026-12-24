import { act, renderHook } from "@testing-library/react";
import { Provider } from "react-redux";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { RequestError } from "@/services/api";
import { authService } from "@/services/auth";
import { createAppStore } from "@/store";
import { sessionCleared, sessionStarted } from "./authSlice";
import { useAuthActions, useAuthState } from "./useAuth";

vi.mock("@/services/auth", () => ({
  authService: {
    sendOtp: vi.fn(),
    verifyOtp: vi.fn(),
    pinLogin: vi.fn(),
    setPin: vi.fn(),
    signOut: vi.fn(),
  },
}));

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
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: true,
  },
};

function renderAuth() {
  const store = createAppStore();
  const wrapper = ({ children }: { children: React.ReactNode }) => (
    <Provider store={store}>{children}</Provider>
  );
  return {
    store,
    ...renderHook(() => ({ state: useAuthState(), actions: useAuthActions() }), { wrapper }),
  };
}

beforeEach(() => {
  vi.mocked(authService.sendOtp).mockReset();
  vi.mocked(authService.verifyOtp).mockReset();
  vi.mocked(authService.pinLogin).mockReset();
  vi.mocked(authService.setPin).mockReset();
  vi.mocked(authService.signOut).mockReset();
});

describe("useAuth", () => {
  it("returns the sent mode and null errors when each call succeeds", async () => {
    vi.mocked(authService.sendOtp).mockResolvedValue({ mode: "otp" });
    vi.mocked(authService.verifyOtp).mockResolvedValue(session);
    vi.mocked(authService.pinLogin).mockResolvedValue(session);
    vi.mocked(authService.setPin).mockResolvedValue({
      ...session.account,
      pinSetupRequired: false,
    });
    vi.mocked(authService.signOut).mockResolvedValue(undefined);
    const { result, store } = renderAuth();
    store.dispatch(sessionStarted({ session, pinReset: false }));

    await act(async () => {
      await expect(result.current.actions.sendCode("+919876543210", "login")).resolves.toEqual({
        mode: "otp",
        error: null,
      });
      await expect(
        result.current.actions.verifyCode("+919876543210", "123456", "login"),
      ).resolves.toBeNull();
      await expect(
        result.current.actions.signInWithPin("+919876543210", "1234"),
      ).resolves.toBeNull();
      await expect(result.current.actions.savePin("1234")).resolves.toBeNull();
      await result.current.actions.signOut();
    });

    expect(store.getState().auth.session).toBeNull();
    expect(result.current.state.session).toBeNull();
  });

  it("returns the fallback sentence when a call fails", async () => {
    vi.mocked(authService.sendOtp).mockRejectedValue(new Error("down"));
    vi.mocked(authService.verifyOtp).mockRejectedValue(new Error("down"));
    vi.mocked(authService.pinLogin).mockRejectedValue(new Error("down"));
    vi.mocked(authService.setPin).mockRejectedValue(new Error("down"));
    const { result } = renderAuth();

    await act(async () => {
      await expect(result.current.actions.sendCode("+919876543210", "login")).resolves.toEqual({
        mode: null,
        error: "Could not send OTP",
      });
      await expect(
        result.current.actions.verifyCode("+919876543210", "000000", "login"),
      ).resolves.toBe("Could not sign in");
      await expect(result.current.actions.signInWithPin("+919876543210", "0000")).resolves.toBe(
        "Could not sign in",
      );
      await expect(result.current.actions.savePin("0000")).resolves.toBe("Could not save PIN");
    });
  });

  it("still clears a session when revoke fails", async () => {
    vi.mocked(authService.signOut).mockRejectedValue(new Error("down"));
    const { result, store } = renderAuth();
    store.dispatch(sessionStarted({ session, pinReset: true }));
    await act(async () => {
      await result.current.actions.signOut();
    });
    expect(store.getState().auth.session).toBeNull();
    // fix round 1, web minor 11: the sign-in page says that the server was not told.
    expect(store.getState().auth.signOutUnheard).toBe(true);
  });

  it("gives no warning when the server had ended the session already", async () => {
    vi.mocked(authService.signOut).mockRejectedValue(new RequestError(401, ""));
    const { result, store } = renderAuth();
    store.dispatch(sessionStarted({ session, pinReset: false }));
    await act(() => result.current.actions.signOut());
    expect(store.getState().auth).toMatchObject({ session: null, signOutUnheard: false });
  });

  // fix round 1, web minor 12
  it("a late sign-out ends its own session, also after a refresh, and never the next one", async () => {
    let answer!: () => void;
    vi.mocked(authService.signOut).mockImplementation(
      () => new Promise<void>((resolve) => (answer = resolve)),
    );
    const { result, store } = renderAuth();
    const next = { ...session, refreshToken: "next" };
    store.dispatch(sessionStarted({ session, pinReset: false }));
    let leaving = result.current.actions.signOut();
    act(() => void store.dispatch(sessionStarted({ session: next, pinReset: false })));
    answer();
    await act(() => leaving);
    expect(store.getState().auth.session).toBeNull();

    act(() => void store.dispatch(sessionStarted({ session, pinReset: false })));
    leaving = result.current.actions.signOut();
    act(() => {
      store.dispatch(sessionCleared());
      store.dispatch(sessionStarted({ session: next, pinReset: false }));
    });
    answer();
    await act(() => leaving);
    expect(store.getState().auth.session).toEqual(next);
  });

  it("clears a signed-out browser that has no refresh token", async () => {
    const { result } = renderAuth();
    await act(async () => {
      await result.current.actions.signOut();
    });
    expect(authService.signOut).not.toHaveBeenCalled();
  });
});
