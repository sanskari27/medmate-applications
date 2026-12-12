import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Input } from "../Input";
import { Select } from "../Select";
import { FilterField } from "./FilterField";

describe("FilterField", () => {
  it("links the label to the control", () => {
    render(
      <FilterField label="Query">
        <Input aria-label="Query" />
      </FilterField>,
    );
    expect(screen.getByText("Query").tagName).toBe("LABEL");
    expect(screen.getByRole("textbox", { name: "Query" })).toBeTruthy();
  });

  it("keeps an id that is already on the control", () => {
    render(
      <FilterField label="Status">
        <Input id="status" aria-label="Status" />
      </FilterField>,
    );
    expect(screen.getByLabelText("Status").id).toBe("status");
  });

  it("links a select that has no id", () => {
    render(
      <FilterField label="Status">
        <Select aria-label="Status">
          <option value="open">Open</option>
        </Select>
      </FilterField>,
    );
    expect(screen.getByRole("combobox", { name: "Status" })).toBeTruthy();
  });

  it("does not invent an id for a plain child", () => {
    const { rerender } = render(
      <FilterField label="Note">
        <span>Just text</span>
      </FilterField>,
    );
    expect(screen.getByText("Note").getAttribute("for")).toBeNull();
    rerender(<FilterField label="Note">Hello</FilterField>);
    expect(screen.getByText("Note").getAttribute("for")).toBeNull();
    expect(screen.getByText("Hello")).toBeTruthy();
  });
});
