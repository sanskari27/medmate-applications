import { describe, expect, it } from "vitest";
import { choiceOptions, documentAccept, PHARMACY_TYPES } from "./options";

describe("options", () => {
  it("builds a select list and the document accept string", () => {
    expect(choiceOptions(PHARMACY_TYPES.map((item) => item.label))[0]).toEqual({
      value: "",
      label: "Select",
    });
    expect(documentAccept()).toContain("pdf");
    expect(documentAccept(true)).not.toContain("pdf");
  });
});
