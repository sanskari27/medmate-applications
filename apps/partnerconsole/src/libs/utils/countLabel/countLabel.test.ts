import { describe, expect, it } from "vitest";
import { countLabel } from "./countLabel";

describe("countLabel", () => {
  it("picks the singular noun for one", () => {
    expect(countLabel(1, "return")).toBe("1 return");
    expect(countLabel(0, "return")).toBe("0 returns");
    expect(countLabel(2, "bill")).toBe("2 bills");
  });
});
