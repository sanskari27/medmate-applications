import { describe, expect, it } from "vitest";
import { isPerson, isPhone, personalProblem } from "./personSearch";

describe("personSearch", () => {
  it("knows a full number and a full address, as the server does", () => {
    for (const text of ["9876543210", "98765 43210", "+91 98765 43210"]) {
      expect(isPhone(text), text).toBe(true);
    }
    for (const text of ["987654321", "1876543210", "98765432101", "asha"]) {
      expect(isPerson(text), text).toBe(false);
    }
    expect(isPerson("asha@shop.in")).toBe(true);
    expect(isPerson("asha@shop")).toBe(false);
  });

  it("keeps numbers and addresses out of the page address, however they are written", () => {
    for (const text of [
      "9",
      "98765 43210",
      "+91-98765",
      "98765.43210",
      "(98765) 43210",
      "+91.(98765)/43210",
      "tel 98765 43210",
      "९८७६५४३२१०",
      "asha@shop.in",
    ]) {
      expect(personalProblem(text), text).toMatch(/cannot be searched here/);
    }
    const id = "0f8fad5b-d9cb-469f-a165-70867728950e";
    for (const text of [id, `${id},${id}`, "0f", "sms", "Asha Rao", "आशा", "RX-2024-118"]) {
      expect(personalProblem(text), text).toBeNull();
    }
  });
});
