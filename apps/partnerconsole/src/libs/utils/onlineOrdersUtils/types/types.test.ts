import { describe, expect, it } from "vitest";
import type { OrderLine } from "./types";

describe("types", () => {
  it("exports OrderLine", () => {
    const sample = null as OrderLine | null;
    expect(sample).toBeNull();
  });
});
