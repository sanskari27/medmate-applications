import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Switch } from "./Switch";

describe("Switch", () => {
  it("reports the checked state and accessible name", () => {
    const view = render(<Switch checked label="Unblock account" />);
    expect(
      screen.getByRole("switch", { name: "Unblock account" }).getAttribute("aria-checked"),
    ).toBe("true");
    view.rerender(<Switch checked={false} label="Block account" />);
    expect(screen.getByRole("switch", { name: "Block account" }).getAttribute("aria-checked")).toBe(
      "false",
    );
  });

  it("stands out from every ground at 3:1 while it is off", () => {
    const light = (hex: string) =>
      [1, 3, 5]
        .map((at) => parseInt(hex.slice(at, at + 2), 16) / 255)
        .map((part) => (part <= 0.03928 ? part / 12.92 : ((part + 0.055) / 1.055) ** 2.4))
        .reduce((sum, part, at) => sum + part * [0.2126, 0.7152, 0.0722][at]!, 0);
    render(<Switch checked={false} label="Shown" />);
    const off = /bg-\[(#[0-9a-f]{6})\]/.exec(
      screen.getByRole("switch", { name: "Shown" }).className,
    );
    // paper, wash-2, canvas and wash of theme.css
    for (const ground of ["#ffffff", "#f0faf4", "#f1f6f2", "#e6f2eb"]) {
      expect((light(ground) + 0.05) / (light(off![1]!) + 0.05)).toBeGreaterThanOrEqual(3);
    }
  });
});
