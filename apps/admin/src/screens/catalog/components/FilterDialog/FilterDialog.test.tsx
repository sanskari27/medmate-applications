import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { emptyFilters } from "@/libs/utils/catalog/model";
import { FilterDialog } from "./FilterDialog";

afterEach(() => {
  cleanup();
});

describe("FilterDialog", () => {
  it("renders the filter title", async () => {
    render(
      <FilterDialog
        filters={emptyFilters}
        onChoose={() => {}}
        onClear={() => {}}
        onClose={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Filters" })).toBeTruthy();
  });

  it("applies each filter and clears them", async () => {
    const onChoose = vi.fn();
    const onClear = vi.fn();
    render(
      <FilterDialog
        filters={{ ...emptyFilters, form: "tab" }}
        onChoose={onChoose}
        onClear={onClear}
        onClose={() => {}}
      />,
    );
    const hidden = { hidden: true } as never;
    fireEvent.change(screen.getByLabelText("Display name", hidden), {
      target: { value: "present" },
    });
    fireEvent.change(screen.getByLabelText("Prescription", hidden), { target: { value: "yes" } });
    fireEvent.change(screen.getByLabelText("Form", hidden), { target: { value: "capsule" } });
    fireEvent.change(screen.getByLabelText("Medicine type", hidden), {
      target: { value: "tablet" },
    });
    fireEvent.change(screen.getByLabelText("FMCG type", hidden), { target: { value: "soap" } });
    fireEvent.change(screen.getByLabelText("Marketer", hidden), { target: { value: "Ada" } });
    fireEvent.click(screen.getByRole("button", { name: "Clear filters", hidden: true } as never));
    expect(onChoose).toHaveBeenCalledWith("displayName", "present");
    expect(onChoose).toHaveBeenCalledWith("prescription", "yes");
    expect(onChoose).toHaveBeenCalledWith("form", "capsule");
    expect(onChoose).toHaveBeenCalledWith("medicineType", "tablet");
    expect(onChoose).toHaveBeenCalledWith("fmcgType", "soap");
    expect(onChoose).toHaveBeenCalledWith("marketer", "Ada");
    expect(onClear).toHaveBeenCalled();
  });
});
