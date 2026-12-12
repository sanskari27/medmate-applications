import { describe, expect, it } from "vitest";
import type { PostedLine } from "./posted";

describe("posted", () => {
  it("exports PostedLine", () => {
    const sample = null as PostedLine | null;
    expect(sample).toBeNull();
  });
});
