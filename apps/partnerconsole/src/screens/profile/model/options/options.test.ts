import { describe, expect, it } from "vitest";
import { choiceOptions, PHARMACY_TYPE_OPTIONS, REGISTRATION_TYPES, INDUSTRIES } from "./options";

describe("options", () => {
  it("exports its helpers", () => {
    expect(choiceOptions).toBeDefined();
    expect(PHARMACY_TYPE_OPTIONS).toBeDefined();
    expect(REGISTRATION_TYPES).toBeDefined();
    expect(INDUSTRIES).toBeDefined();
  });
});
