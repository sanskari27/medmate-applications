import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { emptyFilters } from "@/libs/utils/catalog/model";
import { CatalogFilters } from "./CatalogFilters";

afterEach(() => {
  cleanup();
});

function type(label: string, value: string) {
  const input = screen.getByLabelText(label);
  fireEvent.change(input, { target: { value } });
  fireEvent.submit(input.closest("form")!);
}

describe("CatalogFilters", () => {
  it("applies drug filters", () => {
    const onChoose = vi.fn();
    render(
      <CatalogFilters kind="drug" filters={{ ...emptyFilters, form: "tab" }} onChoose={onChoose} />,
    );
    fireEvent.change(screen.getByLabelText("Display name"), { target: { value: "present" } });
    fireEvent.change(screen.getByLabelText("Prescription"), { target: { value: "yes" } });
    type("Form", "capsule");
    type("Medicine type", "tablet");
    type("Marketer", "Ada");
    expect(onChoose).toHaveBeenCalledWith("displayName", "present");
    expect(onChoose).toHaveBeenCalledWith("prescription", "yes");
    expect(onChoose).toHaveBeenCalledWith("form", "capsule");
    expect(onChoose).toHaveBeenCalledWith("medicineType", "tablet");
    expect(onChoose).toHaveBeenCalledWith("marketer", "Ada");
  });

  it("shows the FMCG type field", () => {
    const onChoose = vi.fn();
    render(<CatalogFilters kind="fmcg" filters={emptyFilters} onChoose={onChoose} />);
    type("FMCG type", "soap");
    expect(onChoose).toHaveBeenCalledWith("fmcgType", "soap");
    expect(screen.queryByLabelText("Prescription")).toBeNull();
  });
});
