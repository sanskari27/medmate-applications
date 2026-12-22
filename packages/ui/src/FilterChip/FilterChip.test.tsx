import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { FilterChip } from "./FilterChip";

describe("FilterChip", () => {
  it("exposes the pressed state", () => {
    render(<FilterChip pressed>Paid</FilterChip>);
    expect(screen.getByRole("button", { name: "Paid" }).getAttribute("aria-pressed")).toBe("true");
  });

  it("leaves an unselected chip resting", () => {
    render(<FilterChip pressed={false}>Open</FilterChip>);
    const chip = screen.getByRole("button", { name: "Open" });
    expect(chip.getAttribute("aria-pressed")).toBe("false");
    expect(chip.className).toContain("bg-wash-2");
  });
});
