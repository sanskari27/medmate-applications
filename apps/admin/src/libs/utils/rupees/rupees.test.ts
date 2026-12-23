import { describe, expect, it } from "vitest";
import { depositProblem, sumRupees } from "./rupees";

describe("sumRupees", () => {
  it("adds without a rounding error", () => {
    expect(sumRupees(["0.10", "0.20", "1000.00"])).toBe("1000.30");
    expect(sumRupees(["10.05", "-4.00"])).toBe("6.05");
    expect(sumRupees([])).toBe("0.00");
  });
});

describe("depositProblem", () => {
  it("accepts only a positive amount up to the cash held", () => {
    expect(depositProblem("500.50", "500.50")).toBeNull();
    expect(depositProblem(" 12 ", "500.00")).toBeNull();
    for (const bad of ["", "0", "0.00", "-5", "1.234", "ten", "1e2"]) {
      expect(depositProblem(bad, "500.00")).toBe("Enter an amount in rupees");
    }
    expect(depositProblem("500.51", "500.50")).toBe("Amount is more than the cash the rider holds");
  });
});
