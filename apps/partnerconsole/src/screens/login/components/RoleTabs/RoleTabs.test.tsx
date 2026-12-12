import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { RoleTabs } from "./RoleTabs";

describe("RoleTabs", () => {
  it("marks the selected role and reports a change", () => {
    const onChange = vi.fn();
    const { rerender } = render(<RoleTabs value="owner" onChange={onChange} />);
    expect(screen.getByRole("radio", { name: "Pharmacy owner" }).getAttribute("aria-checked")).toBe(
      "true",
    );
    fireEvent.click(screen.getByRole("radio", { name: "Staff" }));
    expect(onChange).toHaveBeenCalledWith("staff");
    rerender(<RoleTabs value="staff" onChange={onChange} className="extra" />);
    expect(screen.getByRole("radio", { name: "Staff" }).getAttribute("aria-checked")).toBe("true");
  });
});
