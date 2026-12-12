import { describe, expect, it } from "vitest";
import { canOpenPatients, canUpdatePatients } from "./model";

describe("model", () => {
  it("exports its helpers", () => {
    expect(canOpenPatients("owner", undefined)).toBe(true);
    expect(canOpenPatients("staff", ["patients:read"])).toBe(true);
    expect(canOpenPatients("staff", [])).toBe(false);
    expect(canUpdatePatients("owner", undefined)).toBe(true);
    expect(canUpdatePatients("staff", ["patients:update"])).toBe(true);
    expect(canUpdatePatients(null, undefined)).toBe(false);
  });
});
