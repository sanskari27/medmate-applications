import { describe, expect, it } from "vitest";
import type { AccountType } from "./common.types";

describe("common.types", () => {
  it("exports AccountType", () => {
    const sample = null as AccountType | null;
    expect(sample).toBeNull();
  });
});
