import { describe, expect, it } from "vitest";
import { placeDigits } from "./placeDigits";

describe("placeDigits", () => {
  it("keeps a typed digit and moves focus forward", () => {
    expect(placeDigits("", 6, 0, "4")).toEqual({ value: "4", focus: 1 });
    expect(placeDigits("12", 6, 2, "3")).toEqual({ value: "123", focus: 3 });
  });

  it("accepts a pasted code and stops on the last box", () => {
    expect(placeDigits("", 6, 0, "12 34-56")).toEqual({ value: "123456", focus: 5 });
    expect(placeDigits("", 4, 0, "98765")).toEqual({ value: "9876", focus: 3 });
  });

  it("drops a cleared digit and closes the gap", () => {
    expect(placeDigits("123456", 6, 2, "")).toEqual({ value: "12456", focus: 2 });
  });
});
