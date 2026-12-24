import { describe, expect, it } from "vitest";
import { pharmacyRoleLabel } from "./accountRole";

describe("pharmacyRoleLabel", () => {
  it("names the two portal roles", () => {
    expect(pharmacyRoleLabel("owner")).toBe("Pharmacy owner");
    expect(pharmacyRoleLabel("staff")).toBe("Pharmacy staff");
    expect(pharmacyRoleLabel(null)).toBe("Pharmacy");
    expect(pharmacyRoleLabel("other")).toBe("Pharmacy");
  });
});
