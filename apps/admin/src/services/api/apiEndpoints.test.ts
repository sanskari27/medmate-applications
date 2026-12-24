import { describe, expect, it } from "vitest";
import { authEndpoints } from "./apiEndpoints";

describe("authEndpoints", () => {
  it("names the auth routes the client calls", () => {
    expect(authEndpoints).toEqual({
      sendOtp: "/auth/otp/send",
      verifyOtp: "/auth/otp/verify",
      pin: "/auth/pin",
      setPin: "/auth/pin/set",
      refresh: "/auth/refresh",
      recovery: "/auth/recovery",
      signOut: "/auth/sign-out",
    });
  });
});
