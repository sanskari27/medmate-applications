import { describe, expect, it } from "vitest";
import { displayPhone } from "./phoneUtils";

describe("displayPhone", () => {
  it("groups an Indian mobile number", () => {
    expect(displayPhone("+919876543210")).toBe("+91 98765 43210");
    expect(displayPhone("9876543210")).toBe("+91 98765 43210");
    expect(displayPhone("98765")).toBe("98765");
    expect(displayPhone("   ")).toBe("—");
  });
});
