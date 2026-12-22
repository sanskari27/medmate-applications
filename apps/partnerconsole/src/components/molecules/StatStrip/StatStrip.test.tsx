import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { StatStrip } from "./StatStrip";

afterEach(() => {
  cleanup();
});

describe("StatStrip", () => {
  it("renders nothing when there are no items", () => {
    const { container } = render(<StatStrip items={[]} />);
    expect(container.textContent).toBe("");
  });

  it("shows hints, extras, tones, and clickable cells", () => {
    const onClick = vi.fn();
    render(
      <StatStrip
        className="mb-0"
        items={[
          { label: "SKUs", value: "4", hint: "12 units" },
          {
            key: "low",
            label: "Low stock",
            value: "1",
            valueClass: "text-gold-d",
            extra: <span>spark</span>,
            onClick,
          },
        ]}
      />,
    );
    expect(screen.getByText("12 units")).toBeTruthy();
    expect(screen.getByText("spark")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Low stock/ }));
    expect(onClick).toHaveBeenCalledTimes(1);
  });
});
