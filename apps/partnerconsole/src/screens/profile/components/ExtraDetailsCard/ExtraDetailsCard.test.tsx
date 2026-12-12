import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ExtraDetailsCard } from "./ExtraDetailsCard";

describe("ExtraDetailsCard", () => {
  it("adds a trimmed detail and removes it", () => {
    const onChange = vi.fn();
    const view = render(<ExtraDetailsCard details={[]} onChange={onChange} />);
    const add = screen.getByRole("button", { name: "Add" });
    const key = Object.keys(add).find((name) => name.startsWith("__reactProps"));
    (add as unknown as Record<string, { onClick?: () => void }>)[key ?? ""]?.onClick?.();
    expect(onChange).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Detail label"), { target: { value: "  MSME  " } });
    fireEvent.change(screen.getByLabelText("Detail value"), { target: { value: "  12  " } });
    fireEvent.click(screen.getByRole("button", { name: "Add" }));
    expect(onChange).toHaveBeenCalledWith({ extraDetails: [{ label: "MSME", value: "12" }] });

    const full = Array.from({ length: 20 }, (_, index) => ({ label: `L${index}`, value: "v" }));
    view.rerender(<ExtraDetailsCard details={full} onChange={onChange} />);
    expect((screen.getByRole("button", { name: "Add" }) as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(screen.getAllByRole("button", { name: "Remove" })[0]);
    expect(onChange).toHaveBeenCalledWith({ extraDetails: full.slice(1) });
  });
});
