import { describe, expect, it } from "vitest";
import { phoneDigits } from "./phoneDigits";

describe("phoneDigits", () => {
  it("keeps at most 10 digits and drops a pasted +91", () => {
    expect(phoneDigits("98ab86012345999")).toBe("9886012345");
    expect(phoneDigits("+91 98765 43210")).toBe("9876543210");
    expect(phoneDigits("98765")).toBe("98765");
    expect(phoneDigits("")).toBe("");
  });
});
