import { describe, expect, it } from "vitest";
import {
  loginFieldsSchema,
  otpSchema,
  phoneSchema,
  pinSchema,
  pinSetupSchema,
} from "./auth.schema";

describe("auth.schema", () => {
  it("accepts a complete login and a matching PIN", () => {
    expect(loginFieldsSchema.parse({ phone: "9876543210", otp: "123456", pin: "1234" })).toEqual({
      phone: "9876543210",
      otp: "123456",
      pin: "1234",
    });
    expect(phoneSchema.safeParse("9876543210").success).toBe(true);
    expect(phoneSchema.safeParse("1234567890").success).toBe(false);
    expect(phoneSchema.safeParse("123").success).toBe(false);
    expect(otpSchema.safeParse("123456").success).toBe(true);
    expect(otpSchema.safeParse("123").success).toBe(false);
    expect(pinSchema.safeParse("1234").success).toBe(true);
    expect(pinSchema.safeParse("12").success).toBe(false);
    expect(pinSetupSchema.safeParse({ pin: "1234", again: "1234" }).success).toBe(true);
    const mismatch = pinSetupSchema.safeParse({ pin: "1234", again: "9999" });
    expect(mismatch.success).toBe(false);
  });
});
