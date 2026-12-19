import { describe, expect, it } from "vitest";
import { cn } from "./cn";

describe("cn", () => {
  it("lets the later Tailwind class win", () => {
    expect(cn("px-2", "px-4")).toBe("px-4");
  });

  it("keeps text color when the size is text-13", () => {
    expect(cn("text-primary", "text-13")).toBe("text-primary text-13");
    expect(cn("text-white bg-mid", "text-13")).toBe("text-white bg-mid text-13");
  });
});
