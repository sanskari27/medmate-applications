import { describe, expect, it } from "vitest";
import type { ProblemDetail } from "./api.types";

describe("api.types", () => {
  it("exports ProblemDetail", () => {
    const sample = null as ProblemDetail | null;
    expect(sample).toBeNull();
  });
});
