import { fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/services/auth/authTypes";
import { createAppStore } from "@/store";
import { AuthScreen, type Phase } from "./AuthScreen";

function session(pinConfigured: boolean): Session {
  return {
    accessToken: "access-1",
    tokenType: "Bearer",
    expiresIn: 180,
    refreshToken: "refresh-1",
    refreshExpiresIn: 1800,
    account: {
      id: "account-id",
      accountType: "user",
      role: "master",
      phone: "+919876543210",
      email: "ada@example.com",
      displayName: "Ada",
      masterId: "account-id",
      pinConfigured,
    },
  };
}

function renderScreen(phase: Phase) {
  const onPhase = vi.fn();
  render(
    <Provider store={createAppStore(null)}>
      <AuthScreen phase={phase} onPhase={onPhase} />
    </Provider>,
  );
  return onPhase;
}

function submit(heading: string) {
  const form = screen.getByRole("heading", { name: heading }).closest("form");
  if (!(form instanceof HTMLFormElement)) throw new Error("missing form");
  fireEvent.submit(form);
}

function submitPin() {
  const form = screen.getByRole("button", { name: "Save PIN" }).closest("form");
  if (!(form instanceof HTMLFormElement)) throw new Error("missing form");
  fireEvent.submit(form);
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function deferredResponse() {
  const box: { resolve: (response: Response) => void } = {
    resolve: () => undefined,
  };
  const promise = new Promise<Response>((resolve) => {
    box.resolve = resolve;
  });
  return { promise, resolve: (response: Response) => box.resolve(response) };
}

function holdScreen(phase: Phase, saved: Session | null = null) {
  const onPhase = vi.fn();
  const store = createAppStore(saved);
  const view = render(
    <Provider store={store}>
      <AuthScreen phase={phase} onPhase={onPhase} />
    </Provider>,
  );
  return {
    onPhase,
    show(next: Phase) {
      view.rerender(
        <Provider store={store}>
          <AuthScreen phase={next} onPhase={onPhase} />
        </Provider>,
      );
    },
  };
}

describe("AuthScreen", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("asks for a name, email, and mobile number", () => {
    renderScreen("signup");
    submit("Create your clinic");
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter your name, email, and a 10-digit mobile number",
    );
  });

  it("asks for a mobile number before a PIN", () => {
    renderScreen("login");
    fireEvent.click(screen.getByRole("button", { name: "I have a PIN" }));
    expect(screen.getByRole("alert").textContent).toBe("Enter a 10-digit mobile number");
  });

  it("asks for the 6-digit code", () => {
    renderScreen("code");
    submit("Enter the OTP");
    expect(screen.getByRole("alert").textContent).toBe("Enter the 6-digit code");
  });

  it("asks for the 4-digit PIN", () => {
    renderScreen("pin");
    submit("Enter your PIN");
    expect(screen.getByRole("alert").textContent).toBe("Enter the 4-digit PIN");
  });

  it("asks for a 4-digit PIN when the new PIN is empty", () => {
    renderScreen("set-pin");
    const form = screen.getByRole("button", { name: "Save PIN" }).closest("form");
    if (!(form instanceof HTMLFormElement)) throw new Error("missing form");
    fireEvent.submit(form);
    expect(screen.getByRole("alert").textContent).toBe("Enter a 4-digit PIN");
  });

  it("rejects two PINs that do not match", () => {
    renderScreen("set-pin");
    fireEvent.change(screen.getByLabelText("New PIN, digit 1 of 4"), {
      target: { value: "1234" },
    });
    fireEvent.change(screen.getByLabelText("Confirm PIN, digit 1 of 4"), {
      target: { value: "5678" },
    });
    const form = screen.getByRole("button", { name: "Save PIN" }).closest("form");
    if (!(form instanceof HTMLFormElement)) throw new Error("missing form");
    fireEvent.submit(form);
    expect(screen.getByRole("alert").textContent).toBe("The two PINs do not match");
  });

  it("shows the problem detail from the clinic server", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () =>
          new Response(
            JSON.stringify({
              code: "phone_taken",
              detail: "An account already uses this phone number.",
            }),
            { status: 409, headers: { "content-type": "application/json" } },
          ),
      ),
    );
    renderScreen("login");
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9886012345" } });
    submit("Log in to continue");
    expect((await screen.findByRole("alert")).textContent).toBe(
      "An account already uses this phone number.",
    );
  });

  it("replaces a generic problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () =>
          new Response(JSON.stringify({ code: "unexpected_error", detail: "Request failed" }), {
            status: 500,
            headers: { "content-type": "application/json" },
          }),
      ),
    );
    renderScreen("login");
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9886012345" } });
    submit("Log in to continue");
    expect((await screen.findByRole("alert")).textContent).toBe(
      "The clinic server failed while handling this request. Try again.",
    );
  });

  it("opens set-pin after a fresh login when no PIN is configured", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify(session(false)), { status: 200 })),
    );
    const onPhase = renderScreen("code");
    fireEvent.change(screen.getByLabelText("6-digit code, digit 1 of 6"), {
      target: { value: "123456" },
    });
    submit("Enter the OTP");
    await vi.waitFor(() => expect(onPhase).toHaveBeenCalledWith("set-pin"));
  });

  it("checks the email and the mobile number on their own", () => {
    renderScreen("signup");
    fireEvent.change(screen.getByLabelText("Your name"), { target: { value: "Ada" } });
    submit("Create your clinic");
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter your name, email, and a 10-digit mobile number",
    );
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: "ada@example.com" } });
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "123" } });
    submit("Create your clinic");
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter your name, email, and a 10-digit mobile number",
    );
  });

  it("asks for a mobile number on the login form", () => {
    renderScreen("login");
    submit("Log in to continue");
    expect(screen.getByRole("alert").textContent).toBe("Enter a 10-digit mobile number");
  });

  it("opens login from the intro", () => {
    const onPhase = renderScreen("intro");
    fireEvent.click(screen.getByRole("button", { name: "I already work here · Log in" }));
    expect(onPhase).toHaveBeenCalledWith("login");
  });

  it("returns to the intro", () => {
    const onPhase = renderScreen("signup");
    fireEvent.click(screen.getByRole("button", { name: "← Back" }));
    expect(onPhase).toHaveBeenCalledWith("intro");
  });

  it("opens the PIN form when the mobile number is complete", () => {
    const onPhase = renderScreen("login");
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9886012345" } });
    fireEvent.click(screen.getByRole("button", { name: "I have a PIN" }));
    expect(onPhase).toHaveBeenCalledWith("pin");
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("creates the practice from a signup code", async () => {
    const challenge = {
      phone: "+919886012345",
      purpose: "signup" as const,
      expiresIn: 180,
      pinConfigured: true,
    };
    const otpFail = deferredResponse();
    const otpOk = deferredResponse();
    const resend = deferredResponse();
    const verifyFail = deferredResponse();
    const verifyOk = deferredResponse();
    const queue = [otpFail, otpOk, resend, verifyFail, verifyOk];
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        const next = queue.shift();
        if (!next) throw new Error("unexpected request");
        return next.promise;
      }),
    );
    const held = holdScreen("signup");
    fireEvent.change(screen.getByLabelText("Your name"), { target: { value: " Ada " } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: " ada@example.com " } });
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9886012345" } });
    submit("Create your clinic");
    otpFail.resolve(
      json({ code: "phone_taken", detail: "An account already uses this phone number." }, 409),
    );
    expect((await screen.findByRole("alert")).textContent).toBe(
      "An account already uses this phone number.",
    );

    submit("Create your clinic");
    otpOk.resolve(json(challenge));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledWith("code"));
    held.show("code");
    expect(screen.getByRole("button", { name: "Create the practice" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Resend code" }));
    resend.resolve(json(challenge));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledTimes(2));
    fireEvent.click(screen.getByRole("button", { name: "Use PIN instead" }));
    expect(held.onPhase).toHaveBeenCalledWith("pin");
    fireEvent.click(screen.getByRole("button", { name: "← Back" }));
    expect(held.onPhase).toHaveBeenCalledWith("signup");

    fireEvent.change(screen.getByLabelText("6-digit code, digit 1 of 6"), {
      target: { value: "123456" },
    });
    submit("Enter the OTP");
    verifyFail.resolve(
      json({ code: "otp_not_accepted", detail: "That code was not accepted." }, 401),
    );
    expect((await screen.findByRole("alert")).textContent).toBe("That code was not accepted.");
    submit("Enter the OTP");
    verifyOk.resolve(json(session(true)));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledWith("home"));
  });

  it("logs in with a text code", async () => {
    const challenge = {
      phone: "+919886012345",
      purpose: "login" as const,
      expiresIn: 180,
      pinConfigured: false,
    };
    const sent = deferredResponse();
    const resend = deferredResponse();
    const queue = [sent, resend];
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        const next = queue.shift();
        if (!next) throw new Error("unexpected request");
        return next.promise;
      }),
    );
    const held = holdScreen("login");
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9886012345" } });
    submit("Log in to continue");
    sent.resolve(json(challenge));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledWith("code"));
    held.show("code");
    expect(screen.getByRole("button", { name: "Enter the clinic" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Use PIN instead" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Resend code" }));
    resend.resolve(json(challenge));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledTimes(2));
    fireEvent.click(screen.getByRole("button", { name: "← Back" }));
    expect(held.onPhase).toHaveBeenCalledWith("login");
  });

  it("shows a fault while a PIN is checked", async () => {
    const rejected = deferredResponse();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => rejected.promise),
    );
    holdScreen("pin");
    fireEvent.change(screen.getByLabelText("4-digit PIN, digit 1 of 4"), {
      target: { value: "1234" },
    });
    submit("Enter your PIN");
    expect(await screen.findByRole("button", { name: "Checking…" })).toBeTruthy();
    rejected.resolve(json({ code: "pin_not_accepted", detail: "That PIN was not accepted." }, 401));
    expect((await screen.findByRole("alert")).textContent).toBe("That PIN was not accepted.");
  });

  it("opens home when the PIN account already has a PIN", async () => {
    const home = deferredResponse();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => home.promise),
    );
    const held = holdScreen("pin");
    fireEvent.change(screen.getByLabelText("4-digit PIN, digit 1 of 4"), {
      target: { value: "1234" },
    });
    submit("Enter your PIN");
    home.resolve(json(session(true)));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledWith("home"));
  });

  it("opens set-pin when the PIN account has no PIN", async () => {
    const setup = deferredResponse();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => setup.promise),
    );
    const held = holdScreen("pin");
    fireEvent.change(screen.getByLabelText("4-digit PIN, digit 1 of 4"), {
      target: { value: "1234" },
    });
    submit("Enter your PIN");
    setup.resolve(json(session(false)));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledWith("set-pin"));
  });

  it("texts a code from the PIN form and can go back", async () => {
    const held = holdScreen("pin");
    fireEvent.change(screen.getByLabelText("4-digit PIN, digit 1 of 4"), {
      target: { value: "12" },
    });
    fireEvent.click(screen.getByRole("button", { name: "← Back" }));
    expect(held.onPhase).toHaveBeenCalledWith("login");
    fireEvent.click(screen.getByRole("button", { name: "Text me a code instead" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Enter a 10-digit mobile number");
  });

  it("saves a matching PIN and can skip it", async () => {
    const failed = deferredResponse();
    const saved = deferredResponse();
    const queue = [failed, saved];
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        const next = queue.shift();
        if (!next) throw new Error("unexpected request");
        return next.promise;
      }),
    );
    const held = holdScreen("set-pin", session(false));
    fireEvent.change(screen.getByLabelText("New PIN, digit 1 of 4"), { target: { value: "12" } });
    fireEvent.change(screen.getByLabelText("Confirm PIN, digit 1 of 4"), {
      target: { value: "12" },
    });
    submitPin();
    expect(screen.getByRole("alert").textContent).toBe("Enter a 4-digit PIN");

    fireEvent.change(screen.getByLabelText("New PIN, digit 1 of 4"), { target: { value: "1234" } });
    fireEvent.change(screen.getByLabelText("Confirm PIN, digit 1 of 4"), {
      target: { value: "5678" },
    });
    submitPin();
    expect(screen.getByRole("alert").textContent).toBe("The two PINs do not match");

    fireEvent.change(screen.getByLabelText("Confirm PIN, digit 1 of 4"), {
      target: { value: "1234" },
    });
    submitPin();
    expect(await screen.findByRole("button", { name: "Saving…" })).toBeTruthy();
    failed.resolve(json({ code: "pin_not_accepted", detail: "Choose a different PIN." }, 401));
    expect((await screen.findByRole("alert")).textContent).toBe("Choose a different PIN.");

    submitPin();
    saved.resolve(json({ ...session(false).account, pinConfigured: true }));
    await vi.waitFor(() => expect(held.onPhase).toHaveBeenCalledWith("home"));
    fireEvent.click(screen.getByRole("button", { name: "Skip for now" }));
    expect(held.onPhase).toHaveBeenCalledWith("home");
  });
});
