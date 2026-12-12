import { afterEach, describe, expect, it, vi } from "vitest";
import { sendOtp } from "./authService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("sendOtp", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ mode: "otp" })),
    );
    await expect(
      sendOtp({ phone: "+919876543210", accountType: "pharmacy", purpose: "login" }),
    ).resolves.toEqual({ mode: "otp" });
  });

  it("throws the problem detail when the server rejects the call", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(
      sendOtp({ phone: "+919876543210", accountType: "pharmacy", purpose: "login" }),
    ).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});
