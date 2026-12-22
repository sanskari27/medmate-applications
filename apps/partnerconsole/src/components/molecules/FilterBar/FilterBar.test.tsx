import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { FilterBar, FilterSelect, SearchField } from "./FilterBar";

afterEach(() => {
  cleanup();
});

describe("FilterBar", () => {
  it("searches, selects, and uses the default landmark name", () => {
    const onChange = vi.fn();
    render(
      <FilterBar>
        <SearchField label="Search stock" placeholder="Name" value="" onChange={onChange} />
        <FilterSelect aria-label="Stock" defaultValue="all">
          <option value="all">All</option>
        </FilterSelect>
      </FilterBar>,
    );
    expect(screen.getByRole("search", { name: "Filters" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search stock"), { target: { value: "crocin" } });
    expect(onChange).toHaveBeenCalledWith("crocin");
    expect(screen.getByLabelText("Stock")).toBeTruthy();
  });

  it("accepts a custom landmark name", () => {
    render(
      <FilterBar label="Report filters" className="mb-0">
        <span>Ready</span>
      </FilterBar>,
    );
    expect(screen.getByRole("search", { name: "Report filters" })).toBeTruthy();
  });
});
