import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { Toggle } from "./Toggle";

describe("Toggle", () => {
  it("flips the checked value", () => {
    const onChange = vi.fn();
    render(<Toggle checked={false} onChange={onChange} aria-label="Online" />);
    fireEvent.click(screen.getByRole("switch", { name: "Online" }));
    expect(onChange).toHaveBeenCalledWith(true);
  });

  it("turns a checked switch off", () => {
    const onChange = vi.fn();
    render(<Toggle checked onChange={onChange} aria-label="Online" />);
    const toggle = screen.getByRole("switch", { name: "Online" });
    expect(toggle.className).toContain("bg-mid");
    fireEvent.click(toggle);
    expect(onChange).toHaveBeenCalledWith(false);
  });
});
