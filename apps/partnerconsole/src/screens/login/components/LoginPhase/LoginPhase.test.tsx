import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import type { Session } from "@/libs/types";
import { LoginPhase } from "./LoginPhase";

const authFlags = vi.hoisted(() => ({ emptyIssue: false }));

vi.mock("@/libs/utils/authUtils/auth.schema", async () => {
  const actual = await vi.importActual<typeof import("@/libs/utils/authUtils/auth.schema")>(
    "@/libs/utils/authUtils/auth.schema",
  );
  return {
    ...actual,
    phoneSchema: {
      safeParse(value: unknown) {
        if (authFlags.emptyIssue) {
          return { success: false as const, error: { issues: [{ path: ["phone"] }] } };
        }
        return actual.phoneSchema.safeParse(value);
      },
    },
  };
});

function session(
  role: "owner" | "staff" | null = "owner",
  accountType: "pharmacy" | "admin" = "pharmacy",
): Session {
  return {
    accessToken: "access",
    refreshToken: "refresh",
    expiresIn: 900,
    account: {
      id: "account-id",
      accountType,
      phone: "+919886012345",
      displayName: "Ada",
      pharmacyId: "pharmacy-1",
      pharmacyRole: role,
      verificationStatus: "approved",
      rejection: null,
      subtypes: [],
      permissions: [],
      pinSetupRequired: false,
    },
  };
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function stub(handler: (url: string) => Response | Promise<Response>) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      return handler(url);
    }),
  );
}

function renderPhase() {
  const onBack = vi.fn();
  const store = createAppStore();
  render(
    <Provider store={store}>
      <LoginPhase onBack={onBack} />
    </Provider>,
  );
  return { onBack, store };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  authFlags.emptyIssue = false;
});

describe("LoginPhase", () => {
  it("rejects a short number, a long number, and a failed send", async () => {
    stub((url) => {
      if (url.includes("/auth/otp/send")) return json({ detail: "line busy" }, 400);
      return json({});
    });
    const { onBack, store } = renderPhase();
    const phone = screen.getByLabelText("Mobile number");
    fireEvent.keyDown(phone, { key: "Tab" });
    fireEvent.change(phone, { target: { value: "98ab" } });
    expect((phone as HTMLInputElement).value).toBe("98");
    fireEvent.keyDown(phone, { key: "Enter" });
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(
      screen.queryByText("Enter a 10-digit mobile number, with no spaces or country code."),
    ).toBeNull();
    fireEvent.change(phone, { target: { value: "98860123456" } });
    expect((phone as HTMLInputElement).value).toBe("9886012345");
    fireEvent.keyDown(phone, { key: "Enter" });
    expect(await screen.findByText("line busy")).toBeTruthy();
    stub(() => json({}));
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByText("Could not send OTP")).toBeTruthy();
    authFlags.emptyIssue = true;
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(
      await screen.findByText("Enter a 10-digit mobile number, with no spaces or country code."),
    ).toBeTruthy();
    authFlags.emptyIssue = false;
    fireEvent.click(screen.getByRole("button", { name: /Back/ }));
    expect(onBack).toHaveBeenCalled();
    stub((url) => {
      if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
      if (url.includes("/auth/otp/verify")) return json(session("owner"));
      return json({});
    });
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByText("We sent a 6-digit code to +91 98860 12345.")).toBeTruthy();
    expect(screen.getByText(/No SMS after a minute\? Check the number/)).toBeTruthy();
    fireEvent.change(await screen.findByLabelText("6-digit OTP"), { target: { value: "123456" } });
    fireEvent.click(screen.getByRole("button", { name: /Verify & log in/ }));
    await waitFor(() => expect(store.getState().auth.session?.accessToken).toBe("access"));
  });

  it("signs in with a PIN, resets it, and signs staff in the same way", async () => {
    stub((url) => {
      if (url.includes("/auth/otp/send")) return json({ mode: "pin" });
      if (url.includes("/auth/pin")) return json({ detail: "bad pin" }, 400);
      return json({});
    });
    const view = renderPhase();
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9886012345" } });
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByText("Signing in as +91 98860 12345.")).toBeTruthy();
    const pin = await screen.findByLabelText("4-digit PIN");
    fireEvent.keyDown(pin, { key: "Tab" });
    fireEvent.change(pin, { target: { value: "12ab" } });
    fireEvent.keyDown(pin, { key: "Enter" });
    fireEvent.change(pin, { target: { value: "1234" } });
    fireEvent.click(screen.getByRole("button", { name: /Log in/ }));
    expect(await screen.findByText("bad pin")).toBeTruthy();
    stub((url) => (url.includes("/auth/pin") ? json(session("owner")) : json({})));
    fireEvent.click(screen.getByRole("button", { name: /Log in/ }));
    await waitFor(() => expect(view.store.getState().auth.session?.accessToken).toBe("access"));

    stub((url) => {
      if (url.includes("/auth/otp/send")) return json({ detail: "no reset" }, 400);
      return json({});
    });
    fireEvent.click(screen.getByRole("button", { name: "Forgot PIN" }));
    expect(await screen.findByText("no reset")).toBeTruthy();

    stub((url) => {
      if (url.includes("/auth/otp/send")) return json({ mode: "otp" });
      if (url.includes("/auth/otp/verify")) return json({ detail: "bad code" }, 400);
      return json({});
    });
    fireEvent.click(screen.getByRole("button", { name: "Forgot PIN" }));
    const otp = await screen.findByLabelText("6-digit OTP");
    fireEvent.change(otp, { target: { value: "123" } });
    fireEvent.keyDown(otp, { key: "Enter" });
    fireEvent.change(otp, { target: { value: "123456" } });
    fireEvent.keyDown(otp, { key: "a" });
    fireEvent.click(screen.getByRole("button", { name: /Verify & log in/ }));
    expect(await screen.findByText("bad code")).toBeTruthy();

    stub((url) => {
      if (url.includes("/auth/otp/verify")) return json(session("owner"));
      return json({});
    });
    fireEvent.click(screen.getByRole("button", { name: /Verify & log in/ }));
    await waitFor(() => expect(view.store.getState().auth.session?.accessToken).toBe("access"));

    fireEvent.click(screen.getByRole("button", { name: /Change number/ }));
    expect(screen.getByLabelText("Mobile number")).toBeTruthy();
    stub((url) =>
      url.includes("/auth/otp/send") ? json({ mode: "pin" }) : json(session("staff")),
    );
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    await screen.findByLabelText("4-digit PIN");
    fireEvent.change(screen.getByLabelText("4-digit PIN"), { target: { value: "1234" } });
    stub((url) => {
      if (url.includes("/auth/pin")) return json(session("staff"));
      return json({});
    });
    fireEvent.click(screen.getByRole("button", { name: /Log in/ }));
    await waitFor(() =>
      expect(view.store.getState().auth.session?.account.pharmacyRole).toBe("staff"),
    );
  });

  it("registers a new number when the server answers signup", async () => {
    const bodies: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        bodies.push(JSON.parse(String(init?.body)));
        return json(String(input).includes("/send") ? { mode: "signup" } : session("owner"));
      }),
    );
    const { store } = renderPhase();
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9886012345" } });
    fireEvent.click(screen.getByRole("button", { name: /Continue/ }));
    expect(await screen.findByRole("heading", { name: "Create your pharmacy" })).toBeTruthy();
    expect(screen.getByRole("status").textContent).toMatch(/Joining as staff\? Ask the owner/);
    fireEvent.change(screen.getByLabelText("6-digit OTP"), { target: { value: "123456" } });
    fireEvent.click(screen.getByRole("button", { name: /Verify & continue/ }));
    await waitFor(() => expect(store.getState().auth.session?.accessToken).toBe("access"));
    expect(bodies).toEqual([
      expect.objectContaining({ purpose: "login" }),
      expect.objectContaining({ purpose: "signup", code: "123456" }),
    ]);
  });
});
