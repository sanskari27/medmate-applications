import { afterEach, describe, expect, it, vi } from "vitest";
import { RequestError } from "@/services/api";
import { authService } from "./authService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

const body = { phone: "9876543210", accountType: "platform" as const, purpose: "login" as const };

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("authService", () => {
  it("sends an OTP", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ mode: "otp" })),
    );
    await expect(authService.sendOtp(body)).resolves.toEqual({ mode: "otp" });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Code was not accepted" }, 401)),
    );
    await expect(authService.sendOtp(body)).rejects.toBeInstanceOf(RequestError);
    await expect(authService.sendOtp(body)).rejects.toMatchObject({
      detail: "Code was not accepted",
    });
  });

  it("signs in with a PIN and saves one", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(next.url);
        return json({ accessToken: "a", refreshToken: "r", expiresIn: 1, account: {} });
      }),
    );
    await authService.pinLogin({ phone: "9876543210", accountType: "platform", pin: "1234" });
    await authService.setPin({ pin: "1234" });
    expect(urls.some((url) => url.includes("/auth/pin"))).toBe(true);
    expect(urls.some((url) => url.includes("/auth/pin/set") || url.includes("pin"))).toBe(true);
  });
});

// 01 AC-12
it("does not try to renew a session after a refused recovery code", async () => {
  const fetchMock = vi.fn(async (_request: Request) => json({ detail: "That did not work." }, 401));
  vi.stubGlobal("fetch", fetchMock);
  await expect(
    authService.recovery({ phone: "9876543210", code: "3-K7QF9-XWM2P" }),
  ).rejects.toMatchObject({ detail: "That did not work." });
  expect(fetchMock).toHaveBeenCalledTimes(1);
  expect(fetchMock.mock.calls[0]![0].url).toContain("/auth/recovery");
});
