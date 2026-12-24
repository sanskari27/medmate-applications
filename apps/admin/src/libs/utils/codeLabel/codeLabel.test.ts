import { expect, it } from "vitest";
import { codeLabel, codedReason } from "./codeLabel";

it("writes a code as words, and leaves typed text alone", () => {
  expect(codeLabel("sole_owner")).toBe("Sole owner");
  expect(codeLabel("standalone")).toBe("Standalone");
  expect(codeLabel("GST Retail")).toBe("GST Retail");
  expect(codeLabel("—")).toBe("—");
});

it("writes the reason with its note, and an old one as it was typed", () => {
  expect(codedReason({ reasonLabel: "Drug licence expired", reason: "Since May" })).toBe(
    "Drug licence expired: Since May",
  );
  expect(codedReason({ reasonLabel: "Suspected fraud", reason: null })).toBe("Suspected fraud");
  expect(codedReason({ reasonLabel: null, reason: "Closed" })).toBe("Closed");
});
