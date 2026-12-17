import { describe, expect, it } from "vitest";
import { displayPhone, isValidMobile, nationalPhoneDigits } from "./phoneUtils";

describe("nationalPhoneDigits", () => {
  it("drops a leading 0 or 91 and keeps the last 10", () => {
    expect(nationalPhoneDigits("+91 98453 28051")).toBe("9845328051");
    expect(nationalPhoneDigits("0919845328051")).toBe("9845328051");
    expect(nationalPhoneDigits("09845328051")).toBe("9845328051");
    expect(nationalPhoneDigits("9845328051")).toBe("9845328051");
    expect(nationalPhoneDigits("98ab86012345999")).toBe("9886012345");
    expect(isValidMobile("+91 98453 28051")).toBe(true);
    expect(isValidMobile("1234567890")).toBe(false);
  });
});

describe("displayPhone", () => {
  it("groups an Indian mobile number", () => {
    expect(displayPhone("+919876543210")).toBe("+91 98765 43210");
    expect(displayPhone("9876543210")).toBe("+91 98765 43210");
    expect(displayPhone("98765")).toBe("98765");
    expect(displayPhone("   ")).toBe("—");
  });
});
