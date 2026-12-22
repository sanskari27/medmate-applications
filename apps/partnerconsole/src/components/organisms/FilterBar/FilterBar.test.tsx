import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { FilterBar, FilterChoice, FilterRange } from "./FilterBar";

afterEach(cleanup);

describe("FilterBar", () => {
  it("opens extra filters and clears chips", () => {
    const onClear = vi.fn();
    const onRemove = vi.fn();
    render(
      <FilterBar
        search={<input aria-label="Search" />}
        extraCount={1}
        extra={<p>Amount</p>}
        chips={[{ key: "cash", label: "Cash", onRemove }]}
        onClear={onClear}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "More filters" }));
    expect(screen.getByText("Amount")).toBeTruthy();
    fireEvent.click(screen.getByText("Cash"));
    expect(onRemove).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Clear all" }));
    expect(onClear).toHaveBeenCalled();
  });

  it("renders chips without extra filters or clear", () => {
    const onRemove = vi.fn();
    render(
      <FilterBar
        search={<input aria-label="Search" />}
        extraCount={0}
        chips={[{ key: "cash", label: "Cash", onRemove }]}
      />,
    );
    expect(screen.queryByRole("button", { name: "More filters" })).toBeNull();
    fireEvent.click(screen.getByText("Cash"));
    expect(onRemove).toHaveBeenCalled();
    expect(screen.queryByRole("button", { name: "Clear all" })).toBeNull();
  });

  it("toggles choices and range inputs", () => {
    const onToggle = vi.fn();
    const onMin = vi.fn();
    const onMax = vi.fn();
    render(
      <>
        <FilterChoice
          label="Type"
          selected={["sale"]}
          onToggle={onToggle}
          options={[
            { value: "sale", label: "Sale" },
            { value: "return", label: "Return" },
          ]}
        />
        <FilterRange
          label="Amount"
          min=""
          max=""
          minLabel="Min amount"
          maxLabel="Max amount"
          onMin={onMin}
          onMax={onMax}
        />
      </>,
    );
    fireEvent.click(screen.getByRole("button", { name: "Return" }));
    expect(onToggle).toHaveBeenCalledWith("return");
    fireEvent.change(screen.getByLabelText("Min amount"), { target: { value: "10" } });
    fireEvent.change(screen.getByLabelText("Max amount"), { target: { value: "20" } });
    expect(onMin).toHaveBeenCalledWith("10");
    expect(onMax).toHaveBeenCalledWith("20");
  });
});
