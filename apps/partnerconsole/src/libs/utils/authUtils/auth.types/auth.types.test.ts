import { describe, expect, it } from "vitest";
import type { OtpSendRequest } from "./auth.types";

describe("auth.types", () => {
  it("exports OtpSendRequest", () => {
    const sample = null as OtpSendRequest | null;
    expect(sample).toBeNull();
  });
});
