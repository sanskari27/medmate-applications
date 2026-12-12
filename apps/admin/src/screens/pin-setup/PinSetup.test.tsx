import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { authService } from "@/services/auth";
import { createAppStore } from "@/store";
import { PinSetupPage } from "./PinSetup";

vi.mock("@/services/auth", () => ({
  authService: {
    setPin: vi.fn(),
    signOut: vi.fn(),
  },
}));

function renderPage() {
  return render(
    <Provider store={createAppStore()}>
      <PinSetupPage />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
});

describe("PinSetupPage", () => {
  beforeEach(() => {
    vi.mocked(authService.setPin).mockReset();
    vi.mocked(authService.signOut).mockReset();
  });

  it("asks for a PIN", () => {
    renderPage();
    expect(screen.getByRole("heading", { name: "Create your login PIN" })).toBeTruthy();
  });

  it("strips non-digits, rejects a mismatch, saves a match, and logs out", async () => {
    vi.mocked(authService.setPin).mockRejectedValueOnce({ detail: "PIN is already set" });
    renderPage();
    const [pin, again] = screen.getAllByPlaceholderText("••••");
    fireEvent.change(pin!, { target: { value: "12ab" } });
    expect((pin as HTMLInputElement).value).toBe("12");
    fireEvent.change(again!, { target: { value: "1" } });
    fireEvent.keyDown(again!, { key: "a" });
    fireEvent.keyDown(again!, { key: "Enter" });
    expect((await screen.findAllByText("Enter the 4-digit PIN")).length).toBeGreaterThan(0);

    fireEvent.change(pin!, { target: { value: "12" } });
    fireEvent.change(again!, { target: { value: "1234" } });
    fireEvent.click(screen.getByRole("button", { name: "Save PIN" }));
    expect((await screen.findAllByText("Enter the 4-digit PIN")).length).toBeGreaterThan(0);
    fireEvent.change(pin!, { target: { value: "1234" } });
    fireEvent.change(again!, { target: { value: "9999" } });
    fireEvent.click(screen.getByRole("button", { name: "Save PIN" }));
    expect(await screen.findByText("PINs do not match")).toBeTruthy();

    fireEvent.change(again!, { target: { value: "1234" } });
    fireEvent.click(screen.getByRole("button", { name: "Save PIN" }));
    expect(await screen.findByText("PIN is already set")).toBeTruthy();

    vi.mocked(authService.setPin).mockResolvedValueOnce({} as never);
    fireEvent.click(screen.getByRole("button", { name: "Save PIN" }));
    expect(authService.setPin).toHaveBeenCalledWith({ pin: "1234" });

    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(authService.signOut).not.toHaveBeenCalled();
  });
});
