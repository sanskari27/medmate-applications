import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { FilterDays, FilterSelect, FilterTabs, SearchField } from "./Filters";

beforeEach(() => void vi.useFakeTimers());
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe("SearchField", () => {
  function show() {
    const onSearch = vi.fn();
    const field = (value: string) => (
      <SearchField label="Search orders" hint="Phone" value={value} onSearch={onSearch} />
    );
    const view = render(field(""));
    const input = screen.getByLabelText("Search orders") as HTMLInputElement;
    return { onSearch, input, value: (value: string) => view.rerender(field(value)) };
  }

  it("searches once when the typing stops, or at once with Enter", () => {
    const { onSearch, input } = show();
    fireEvent.change(input, { target: { value: " ri" } });
    act(() => vi.advanceTimersByTime(200));
    fireEvent.change(input, { target: { value: " ria " } });
    expect(onSearch).not.toHaveBeenCalled();
    act(() => vi.advanceTimersByTime(400));
    expect(onSearch.mock.calls).toEqual([["ria"]]);
    fireEvent.change(input, { target: { value: "asha" } });
    fireEvent.submit(input);
    act(() => vi.advanceTimersByTime(400));
    expect(onSearch.mock.calls).toEqual([["ria"], ["asha"]]);
  });

  it("leaves Enter on an unchanged search to the list around it", () => {
    const onSearch = vi.fn();
    const again = vi.fn();
    render(
      <div onSubmit={again}>
        <SearchField label="Search orders" hint="Phone" value="ria" onSearch={onSearch} />
      </div>,
    );
    const input = screen.getByLabelText("Search orders");
    fireEvent.submit(input);
    expect(again).toHaveBeenCalledTimes(1);
    expect(onSearch).not.toHaveBeenCalled();
    fireEvent.change(input, { target: { value: "asha" } });
    fireEvent.submit(input);
    expect(again).toHaveBeenCalledTimes(1);
    expect(onSearch.mock.calls).toEqual([["asha"]]);
  });

  it("says only after Enter what is wrong with the text", () => {
    const onSearch = vi.fn();
    render(
      <SearchField
        label="Phone"
        hint="Full number"
        value=""
        check={(text) => (text.length < 10 ? "Type the full number." : null)}
        onSearch={onSearch}
      />,
    );
    const input = screen.getByLabelText<HTMLInputElement>("Phone");
    fireEvent.change(input, { target: { value: "98000" } });
    act(() => vi.advanceTimersByTime(400));
    expect(screen.queryByRole("alert")).toBeNull();
    fireEvent.submit(input);
    expect(screen.getByRole("alert").textContent).toBe("Type the full number.");
    expect(input.getAttribute("aria-invalid")).toBe("true");
    fireEvent.change(input, { target: { value: "9800011122" } });
    expect(screen.queryByRole("alert")).toBeNull();
    act(() => vi.advanceTimersByTime(400));
    expect(onSearch.mock.calls).toEqual([["9800011122"]]);
    fireEvent.change(input, { target: { value: "" } });
    act(() => vi.advanceTimersByTime(400));
    expect(onSearch).toHaveBeenLastCalledWith("");
  });

  it("follows Back and Clear filters, and never loses typed text", () => {
    const { input, value } = show();
    fireEvent.change(input, { target: { value: "ria" } });
    act(() => vi.advanceTimersByTime(400));
    fireEvent.change(input, { target: { value: "ria n" } });
    value("ria");
    expect(input.value).toBe("ria n");
    act(() => vi.advanceTimersByTime(400));
    value("");
    expect(input.value).toBe("");
  });
});

describe("FilterSelect and FilterTabs", () => {
  it("say what is chosen", () => {
    const onChange = vi.fn();
    render(
      <>
        <FilterSelect
          label="Sort"
          value="newest"
          options={[
            ["newest", "Newest first"],
            ["oldest", "Oldest first"],
          ]}
          onChange={onChange}
        />
        <FilterTabs
          label="Status"
          value=""
          options={[
            { value: "", label: "All" },
            { value: "open", label: "Open", count: 3 },
          ]}
          onChange={onChange}
        />
      </>,
    );
    fireEvent.change(screen.getByLabelText("Sort"), { target: { value: "oldest" } });
    expect(screen.getByRole("button", { name: "All" }).getAttribute("aria-pressed")).toBe("true");
    fireEvent.click(screen.getByRole("button", { name: "Open 3" }));
    expect(onChange.mock.calls).toEqual([["oldest"], ["open"]]);
  });
});

describe("FilterDays", () => {
  it("changes one day at a time", () => {
    const onChange = vi.fn();
    render(<FilterDays from="2026-12-01" to="2026-12-24" onChange={onChange} />);
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-11-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "" } });
    expect(onChange.mock.calls).toEqual([[{ from: "2026-11-01" }], [{ to: "" }]]);
  });

  it("keeps the period inside its limit by moving the other day", () => {
    const onChange = vi.fn();
    render(<FilterDays from="2026-12-01" to="2026-12-24" limit={92} onChange={onChange} />);
    for (const [label, value] of [
      ["From", "2026-11-01"],
      ["From", "2026-01-01"],
      ["From", "2026-12-31"],
      ["To", "2026-12-20"],
      ["To", "2027-06-01"],
      ["To", "2026-10-01"],
    ]) {
      fireEvent.change(screen.getByLabelText(label!), { target: { value } });
    }
    expect(onChange.mock.calls.flat()).toEqual([
      { from: "2026-11-01", to: "2026-12-24" },
      { from: "2026-01-01", to: "2026-04-02" },
      { from: "2026-12-31", to: "2026-12-31" },
      { from: "2026-12-01", to: "2026-12-20" },
      { from: "2027-03-02", to: "2027-06-01" },
      { from: "2026-10-01", to: "2026-10-01" },
    ]);
  });

  it("waits for a whole year, and puts back a day that was left empty", () => {
    const onChange = vi.fn();
    render(<FilterDays from="2026-12-01" to="2026-12-24" limit={92} onChange={onChange} />);
    const from = screen.getByLabelText<HTMLInputElement>("From");
    for (const value of ["0002-12-01", ""]) {
      fireEvent.change(from, { target: { value } });
      expect(from.value).toBe(value);
    }
    fireEvent.blur(from);
    expect(from.value).toBe("2026-12-01");
    expect(onChange).not.toHaveBeenCalled();
  });
});
