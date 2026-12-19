import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { emptyFilters } from "@/libs/utils/catalog/model";
import { CatalogFilters } from "./CatalogFilters";

afterEach(() => {
  cleanup();
});

describe("CatalogFilters", () => {
  it("applies drug filters and clears them", () => {
    const onChoose = vi.fn();
    const onClear = vi.fn();
    render(
      <CatalogFilters
        kind="drug"
        filters={{ ...emptyFilters, form: "tab" }}
        onChoose={onChoose}
        onClear={onClear}
      />,
    );
    fireEvent.change(screen.getByLabelText("Display name"), { target: { value: "present" } });
    fireEvent.change(screen.getByLabelText("Prescription"), { target: { value: "yes" } });
    fireEvent.change(screen.getByLabelText("Form"), { target: { value: "capsule" } });
    fireEvent.change(screen.getByLabelText("Medicine type"), { target: { value: "tablet" } });
    fireEvent.change(screen.getByLabelText("Marketer"), { target: { value: "Ada" } });
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    expect(onChoose).toHaveBeenCalledWith("displayName", "present");
    expect(onChoose).toHaveBeenCalledWith("prescription", "yes");
    expect(onChoose).toHaveBeenCalledWith("form", "capsule");
    expect(onChoose).toHaveBeenCalledWith("medicineType", "tablet");
    expect(onChoose).toHaveBeenCalledWith("marketer", "Ada");
    expect(onClear).toHaveBeenCalled();
  });

  it("shows the FMCG type field", () => {
    const onChoose = vi.fn();
    render(
      <CatalogFilters kind="fmcg" filters={emptyFilters} onChoose={onChoose} onClear={() => {}} />,
    );
    fireEvent.change(screen.getByLabelText("FMCG type"), { target: { value: "soap" } });
    expect(onChoose).toHaveBeenCalledWith("fmcgType", "soap");
    expect(screen.queryByLabelText("Prescription")).toBeNull();
  });
});
