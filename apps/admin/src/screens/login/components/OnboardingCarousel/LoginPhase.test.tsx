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
    const phone = screen.getByPlaceholderText("98860 12345");
    fireEvent.change(phone, { target: { value: "12ab" } });
    fireEvent.keyDown(phone, { key: "a" });
    fireEvent.keyDown(phone, { key: "Enter" });
    fireEvent.change(phone, { target: { value: "98860123456" } });
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByText("Enter a 10-digit mobile number")).toBeTruthy();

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
});
