import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { DateRangePicker } from "./DateRangePicker";

afterEach(cleanup);

describe("DateRangePicker", () => {
  it("opens relative presets and custom dates in one field", () => {
    const onChange = vi.fn();
    render(
      <DateRangePicker
        preset="this-month"
        from="2026-12-01"
        to="2026-12-31"
        today="2026-12-20"
        onChange={onChange}
      />,
    );
    expect(screen.getByRole("button", { name: "Date range" }).textContent).toContain("This Month");
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("option", { name: /Today/ }));
    expect(onChange).toHaveBeenCalledWith({
      preset: "today",
      from: "2026-12-20",
      to: "2026-12-20",
    });
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("option", { name: "Custom" }));
    expect(onChange).toHaveBeenCalledWith({
      preset: "custom",
      from: "2026-12-01",
      to: "2026-12-31",
    });
  });

  it("edits custom from and to dates", () => {
    const onChange = vi.fn();
    render(
      <DateRangePicker
        preset="custom"
        from="2026-11-20"
        to="2026-12-19"
        today="2026-12-20"
        onChange={onChange}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-31" } });
    expect(onChange).toHaveBeenCalledWith({
      preset: "custom",
      from: "2026-01-01",
      to: "2026-12-19",
    });
    expect(onChange).toHaveBeenCalledWith({
      preset: "custom",
      from: "2026-11-20",
      to: "2026-01-31",
    });
    fireEvent.mouseDown(screen.getByRole("button", { name: "Date range" }));
    expect(screen.getByRole("listbox")).toBeTruthy();
    fireEvent.mouseDown(document.body);
    expect(screen.queryByRole("listbox")).toBeNull();
  });
});
