import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { CardTitle, ProfileSelect, ToggleRow } from "./controls";

describe("profile controls", () => {
  it("renders a title, a select, and a labelled toggle", () => {
    const onChange = vi.fn();
    const onToggle = vi.fn();
    const view = render(
      <div>
        <CardTitle>Business</CardTitle>
        <ProfileSelect
          id="state"
          value=""
          options={[
            { value: "", label: "Select" },
            { value: "KA", label: "Karnataka" },
          ]}
          onChange={onChange}
        />
        <ToggleRow label="TDS" on onToggle={onToggle} />
      </div>,
    );
    fireEvent.change(screen.getByRole("combobox"), { target: { value: "KA" } });
    expect(onChange).toHaveBeenCalledWith("KA");
    fireEvent.click(screen.getByRole("switch", { name: "TDS" }));
    expect(onToggle).toHaveBeenCalledOnce();
    view.rerender(
      <div>
        <ProfileSelect
          id="state"
          value="KA"
          disabled
          options={[{ value: "KA", label: "Karnataka" }]}
          onChange={onChange}
        />
        <ToggleRow label="TCS" on={false} badge="New" onToggle={onToggle} />
      </div>,
    );
    expect(screen.getByText("New")).toBeTruthy();
    expect((screen.getByRole("combobox") as HTMLSelectElement).disabled).toBe(true);
  });
});
