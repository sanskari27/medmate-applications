import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authService } from "@/services/auth";
import { createAppStore } from "@/store";
import { LoginPhase } from "./LoginPhase";

vi.mock("@/services/auth", () => ({
  authService: {
    sendOtp: vi.fn(),
    verifyOtp: vi.fn(),
    pinLogin: vi.fn(),
    recovery: vi.fn(),
  },
}));

const session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "admin" as const,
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

function renderPhase() {
  return render(
    <Provider store={createAppStore()}>
      <LoginPhase onBack={vi.fn()} />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe("LoginPhase", () => {
  it("asks for a mobile number", () => {
    renderPhase();
    expect(screen.getByRole("heading", { name: "Sign in" })).toBeTruthy();
    expect(screen.getByText("Mobile number")).toBeTruthy();
  });

  it("walks phone, pin, and otp failures and successes", async () => {
    renderPhase();
    const phone = screen.getByPlaceholderText("98XXXXXXXX");
    fireEvent.change(phone, { target: { value: "12ab" } });
    fireEvent.keyDown(phone, { key: "a" });
    fireEvent.keyDown(phone, { key: "Enter" });
    fireEvent.change(phone, { target: { value: "98860123456" } });
    expect((phone as HTMLInputElement).value).toBe("9886012345");

    fireEvent.change(phone, { target: { value: "9886012345" } });
    vi.mocked(authService.sendOtp).mockRejectedValueOnce({ detail: "Too many codes" });
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByText("Too many codes")).toBeTruthy();

    vi.mocked(authService.sendOtp).mockResolvedValueOnce({} as never);
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByText("Could not send OTP")).toBeTruthy();

    vi.mocked(authService.sendOtp).mockResolvedValueOnce({ mode: "pin" });
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByRole("heading", { name: "Enter your PIN" })).toBeTruthy();
    const pin = screen.getByPlaceholderText("••••");
    fireEvent.change(pin, { target: { value: "12a" } });
    fireEvent.keyDown(pin, { key: "a" });
    fireEvent.keyDown(pin, { key: "Enter" });
    fireEvent.change(pin, { target: { value: "1234" } });
    vi.mocked(authService.pinLogin).mockRejectedValueOnce({ detail: "Wrong PIN" });
    fireEvent.click(screen.getByRole("button", { name: "Log in" }));
    expect(await screen.findByText("Wrong PIN")).toBeTruthy();
    vi.mocked(authService.pinLogin).mockResolvedValueOnce(session);
    fireEvent.click(screen.getByRole("button", { name: "Log in" }));

    vi.mocked(authService.sendOtp).mockRejectedValueOnce({ detail: "Reset failed" });
    fireEvent.click(screen.getByRole("button", { name: "Forgot PIN" }));
    await waitFor(() => {
      expect(authService.sendOtp).toHaveBeenCalledWith(
        expect.objectContaining({ purpose: "pin_reset" }),
      );
    });

    vi.mocked(authService.sendOtp).mockResolvedValueOnce({ mode: "otp" });
    fireEvent.click(screen.getByRole("button", { name: "Forgot PIN" }));
    expect(await screen.findByRole("heading", { name: "Enter the OTP" })).toBeTruthy();
    expect(screen.getByText(/No SMS after a minute\? Check the number/)).toBeTruthy();
    const otp = screen.getByPlaceholderText("••••••");
    fireEvent.change(otp, { target: { value: "12" } });
    fireEvent.keyDown(otp, { key: "a" });
    fireEvent.keyDown(otp, { key: "Enter" });
    fireEvent.change(otp, { target: { value: "123456" } });
    vi.mocked(authService.verifyOtp).mockRejectedValueOnce({ detail: "Bad code" });
    fireEvent.click(screen.getByRole("button", { name: /Verify/ }));
    expect(await screen.findByText("Bad code")).toBeTruthy();
    vi.mocked(authService.verifyOtp).mockResolvedValueOnce(session);
    fireEvent.click(screen.getByRole("button", { name: /Verify/ }));
    fireEvent.click(screen.getByRole("button", { name: /Change number/ }));
    expect(screen.getByRole("heading", { name: "Sign in" })).toBeTruthy();
  });

  // 01 AC-12
  it("signs in with a recovery code that reaches neither the store nor an action", async () => {
    vi.mocked(authService.recovery)
      .mockRejectedValueOnce({ detail: "That did not work." })
      .mockResolvedValueOnce(session);
    const store = createAppStore();
    const seen: unknown[] = [];
    const dispatch = store.dispatch;
    store.dispatch = ((action: never) => {
      seen.push(action);
      return dispatch(action);
    }) as typeof dispatch;
    store.subscribe(() => seen.push(store.getState()));
    render(
      <Provider store={store}>
        <LoginPhase onBack={vi.fn()} />
      </Provider>,
    );
    const link = () => screen.getByRole("button", { name: "No SMS? Use a recovery code" });
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9886012345" },
    });
    fireEvent.click(link());
    fireEvent.click(screen.getByRole("button", { name: /Back to the SMS code/ }));
    fireEvent.click(link());
    // fix round 1, web minor 10
    expect(screen.getByText(/Only admins have recovery codes/)).toBeTruthy();
    const code = screen.getByLabelText("Recovery code");
    fireEvent.keyDown(code, { key: "Enter" });
    expect(authService.recovery).not.toHaveBeenCalled();
    fireEvent.change(code, { target: { value: "3-k7qf9-xwm2p" } });
    fireEvent.change(screen.getByPlaceholderText("98XXXXXXXX"), {
      target: { value: "9886012346" },
    });
    fireEvent.keyDown(code, { key: "a" });
    fireEvent.keyDown(code, { key: "Enter" });
    expect(await screen.findByText("That did not work.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Sign in" }));
    await waitFor(() => expect(store.getState().auth.session).toEqual(session));
    expect(authService.recovery).toHaveBeenLastCalledWith({
      phone: "9886012346",
      code: "3-K7QF9-XWM2P",
    });
    expect(seen.length).toBeGreaterThan(0);
    expect(JSON.stringify(seen).toUpperCase()).not.toContain("K7QF9");
  });
});
