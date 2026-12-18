import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Select } from "./Select";

describe("Select", () => {
  it("renders a select", () => {
    render(
      <Select aria-label="Role">
        <option value="owner">Owner</option>
      </Select>,
    );
    expect(screen.getByRole("combobox", { name: "Role" }).getAttribute("data-slot")).toBe("select");
  });

  it("shakes when a refuse ticks", () => {
    render(
      <Select aria-label="Kind" shakeOnError={2}>
        <option value="percent">%</option>
      </Select>,
    );
    expect(screen.getByRole("combobox", { name: "Kind" }).className).toContain("pd-shake-even");
    expect(screen.getByRole("combobox", { name: "Kind" }).className).toContain("focus:border-rose");
  });
});
