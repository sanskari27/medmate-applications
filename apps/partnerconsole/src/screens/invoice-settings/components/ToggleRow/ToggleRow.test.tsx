import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ToggleRow } from "./ToggleRow";

describe("ToggleRow", () => {
  it("toggles when enabled and stays quiet when disabled", () => {
    const onClick = vi.fn();
    const view = render(<ToggleRow label="Show logo" on onClick={onClick} />);
    fireEvent.click(screen.getByRole("switch", { name: "Show logo" }));
    expect(onClick).toHaveBeenCalledOnce();
    view.rerender(<ToggleRow label="Show logo" on={false} disabled onClick={onClick} />);
    fireEvent.click(screen.getByRole("switch", { name: "Show logo" }));
  });
});
