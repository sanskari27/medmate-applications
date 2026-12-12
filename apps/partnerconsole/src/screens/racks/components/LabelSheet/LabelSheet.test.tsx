import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { RackGroup } from "@/screens/racks/model/model";
import { LabelSheet } from "./LabelSheet";

const groups: RackGroup[] = [
  { code: "A1", zone: "A", items: [] },
  { code: "B2", zone: "B", items: [] },
];

describe("LabelSheet", () => {
  it("prints the labels and closes from the backdrop, the icon, and the button", () => {
    const onClose = vi.fn();
    const print = vi.spyOn(window, "print").mockImplementation(() => undefined);
    render(<LabelSheet groups={groups} onClose={onClose} />);
    expect(screen.getByText("RACK A")).toBeTruthy();
    expect(screen.getByText("B2")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Print labels" }));
    expect(print).toHaveBeenCalledOnce();
    const dialog = screen.getByRole("dialog", { name: "Rack labels" });
    fireEvent.click(dialog);
    expect(onClose).not.toHaveBeenCalled();
    const [icon, text] = screen.getAllByRole("button", { name: "Close" });
    fireEvent.click(icon);
    fireEvent.click(text);
    fireEvent.click(dialog.parentElement as HTMLElement);
    expect(onClose).toHaveBeenCalledTimes(3);
    print.mockRestore();
  });
});
