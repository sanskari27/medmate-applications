import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { pinSetupSchema } from "@/libs/utils/authUtils/auth.schema";
import { PinSetupPage } from "./PinSetup";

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
    pinSetupRequired: true,
  },
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

function renderPage() {
  const store = createAppStore();
  render(
    <Provider store={store}>
      <PinSetupPage />
    </Provider>,
  );
  return store;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("PinSetupPage", () => {
  it("rejects a mismatch, saves a matching pin, and logs out", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ ...session.account, pinSetupRequired: false })),
    );
    const store = renderPage();
    const logo = screen.getByRole("img", { name: "MedMate Partner Console" });
    expect(logo.className).toContain("self-center");
    expect(logo.getAttribute("src")).toMatch(/medmate-logo-light/);
    const [pin, again] = screen.getAllByPlaceholderText("••••");
    fireEvent.change(pin, { target: { value: "12ab" } });
    expect((pin as HTMLInputElement).value).toBe("12");
    fireEvent.change(pin, { target: { value: "1234" } });
    fireEvent.change(again, { target: { value: "5678" } });
    fireEvent.click(screen.getByRole("button", { name: /Save PIN/ }));
    expect(await screen.findByText(/match/i)).toBeTruthy();

    fireEvent.change(again, { target: { value: "1234" } });
    fireEvent.keyDown(again, { key: "Enter" });
    await waitFor(() =>
      expect(store.getState().auth.session?.account.pinSetupRequired).toBe(false),
    );

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "weak" }, 400)),
    );
    fireEvent.click(screen.getByRole("button", { name: /Save PIN/ }));
    expect(await screen.findByText("weak")).toBeTruthy();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "no" }, 400)),
    );
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    await waitFor(() => expect(store.getState().auth.session).toBeNull());
  });

  it("shows a pin error for a short pin and ignores other keys", () => {
    writeSession(session);
    renderPage();
    const [pin, again] = screen.getAllByPlaceholderText("••••");
    fireEvent.change(pin, { target: { value: "12" } });
    fireEvent.change(again, { target: { value: "1234" } });
    fireEvent.keyDown(again, { key: "Tab" });
    fireEvent.keyDown(again, { key: "Enter" });
    expect(screen.getByText("Enter your 4-digit PIN.")).toBeTruthy();
    vi.spyOn(pinSetupSchema, "safeParse").mockReturnValue({
      success: false,
      error: { issues: [{ path: ["pin"], message: "PIN only" }] },
    } as ReturnType<typeof pinSetupSchema.safeParse>);
    fireEvent.change(pin, { target: { value: "1234" } });
    fireEvent.change(again, { target: { value: "1234" } });
    fireEvent.click(screen.getByRole("button", { name: /Save PIN/ }));
    expect(screen.getByText("PIN only")).toBeTruthy();
    vi.mocked(pinSetupSchema.safeParse).mockRestore();
  });

  it("logs out when there is no session", async () => {
    sessionStorage.clear();
    const store = renderPage();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(store.getState().auth.session).toBeNull();
  });
});
