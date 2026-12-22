import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { DateRangePicker, formatRangeDay, matchDateRange, placeMenu } from "./DateRangePicker";

afterEach(() => {
  cleanup();
});

const choices = [
  { key: "today", label: "Today", from: "2026-12-22", to: "2026-12-22" },
  { key: "week", label: "This Week", from: "2026-12-21", to: "2026-12-27" },
  { key: "all", label: "All" },
  { key: "custom", label: "Custom" },
];

describe("DateRangePicker", () => {
  it("matches open, preset, and custom ranges", () => {
    expect(matchDateRange("", "", choices)).toBe("all");
    expect(matchDateRange("2026-12-22", "2026-12-22", choices)).toBe("today");
    expect(matchDateRange("2026-01-01", "2026-01-02", choices)).toBe("custom");
    expect(matchDateRange("2026-12-22", "", choices)).toBe("custom");
    expect(matchDateRange("", "", [{ key: "today", label: "Today", from: "a", to: "a" }])).toBe(
      "custom",
    );
    expect(formatRangeDay("2026-12-22")).toMatch(/22/);
    expect(formatRangeDay("bad")).toBe("bad");
    expect(
      placeMenu(
        { left: 20, right: 120, top: 40, bottom: 76 },
        { width: 340, height: 200 },
        { width: 1200, height: 800 },
      ),
    ).toEqual({ left: 20, top: 82, maxHeight: 710 });
    expect(
      placeMenu(
        { left: 980, right: 1100, top: 40, bottom: 76 },
        { width: 340, height: 200 },
        { width: 1200, height: 800 },
      ).left,
    ).toBe(760);
    expect(
      placeMenu(
        { left: -20, right: 40, top: 40, bottom: 76 },
        { width: 340, height: 200 },
        { width: 300, height: 800 },
      ).left,
    ).toBe(8);
    const up = placeMenu(
      { left: 20, right: 120, top: 700, bottom: 736 },
      { width: 340, height: 400 },
      { width: 1200, height: 800 },
    );
    expect(up.top).toBeLessThan(700);
    expect(up.maxHeight).toBe(686);
    expect(
      placeMenu(
        { left: 20, right: 120, top: 20, bottom: 56 },
        { width: 340, height: 180 },
        { width: 1200, height: 200 },
      ).top,
    ).toBe(62);
  });

  it("opens presets, nests custom dates, and closes on escape or outside click", () => {
    const onChoice = vi.fn();
    const onFrom = vi.fn();
    const onTo = vi.fn();
    const { rerender } = render(
      <DateRangePicker
        value="today"
        from="2026-12-22"
        to="2026-12-22"
        choices={choices}
        onChoice={onChoice}
        onFrom={onFrom}
        onTo={onTo}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    expect(screen.getByLabelText("Date range choices")).toBeTruthy();
    expect(
      screen.getByText(`${formatRangeDay("2026-12-22")} – ${formatRangeDay("2026-12-22")}`),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "This Week" }));
    expect(onChoice).toHaveBeenCalledWith("week");
    expect(screen.queryByLabelText("Date range choices")).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    expect(onChoice).toHaveBeenCalledWith("custom");
    rerender(
      <DateRangePicker
        value="custom"
        from="2026-01-01"
        to="2026-01-31"
        choices={choices}
        onChoice={onChoice}
        onFrom={onFrom}
        onTo={onTo}
      />,
    );
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-02-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-02-28" } });
    expect(onFrom).toHaveBeenCalledWith("2026-02-01");
    expect(onTo).toHaveBeenCalledWith("2026-02-28");
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByLabelText("Date range choices")).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.mouseDown(screen.getByRole("button", { name: "Date range" }));
    expect(screen.getByLabelText("Date range choices")).toBeTruthy();
    fireEvent.mouseDown(screen.getByRole("button", { name: "This Week" }));
    expect(screen.getByLabelText("Date range choices")).toBeTruthy();
    fireEvent.keyDown(document, { key: "Tab" });
    expect(screen.getByLabelText("Date range choices")).toBeTruthy();
    fireEvent.mouseDown(document.body);
    expect(screen.queryByLabelText("Date range choices")).toBeNull();
  });

  it("shows all-dates and partial captions", () => {
    render(
      <DateRangePicker
        label="Sale period"
        value="all"
        from=""
        to=""
        choices={[
          { key: "all", label: "All" },
          { key: "open", label: "Open", from: "2026-12-01" },
          { key: "until", label: "Until", to: "2026-12-31" },
          { key: "blank", label: "Blank" },
          { key: "custom", label: "Custom" },
        ]}
        onChoice={vi.fn()}
        onFrom={vi.fn()}
        onTo={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Sale period" }));
    expect(screen.getByText("All dates")).toBeTruthy();
    expect(screen.getByText("2026-12-01")).toBeTruthy();
    expect(screen.getByText("2026-12-31")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Blank" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Sale period" }));
    expect(screen.queryByLabelText("Sale period choices")).toBeNull();
  });

  it("falls back to Custom when the value is unknown or incomplete", () => {
    const { rerender } = render(
      <DateRangePicker
        value="missing"
        from=""
        to=""
        choices={choices}
        onChoice={vi.fn()}
        onFrom={vi.fn()}
        onTo={vi.fn()}
      />,
    );
    expect(screen.getByRole("button", { name: "Date range" }).textContent).toContain("Custom");
    rerender(
      <DateRangePicker
        value="custom"
        from="2026-01-01"
        to=""
        choices={choices}
        onChoice={vi.fn()}
        onFrom={vi.fn()}
        onTo={vi.fn()}
      />,
    );
    expect(screen.getByRole("button", { name: "Date range" }).textContent).toContain("Custom");
  });
});
