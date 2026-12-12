import { describe, expect, it } from "vitest";
import { phoneSchema, pinSetupSchema } from "./auth.schema";

describe("auth schema", () => {
  it("accepts a 10-digit phone and rejects mismatched PINs", () => {
    expect(phoneSchema.safeParse("9886012345").success).toBe(true);
    expect(phoneSchema.safeParse("123").success).toBe(false);
    const pins = pinSetupSchema.safeParse({ pin: "1234", again: "1235" });
    expect(pins.success).toBe(false);
  });
});
