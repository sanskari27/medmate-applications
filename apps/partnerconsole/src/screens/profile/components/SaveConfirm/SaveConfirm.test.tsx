import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { SaveConfirm } from "./SaveConfirm";

describe("SaveConfirm", () => {
  it("confirms a review save and cancels a safe one", () => {
    const onCancel = vi.fn();
    const onConfirm = vi.fn();
    const view = render(
      <SaveConfirm
        review
        saving={false}
        error="Could not save"
        onCancel={onCancel}
        onConfirm={onConfirm}
      />,
    );
    expect(screen.getByText(/sent for review/)).toBeTruthy();
    expect(screen.getByText("Could not save")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    expect(onConfirm).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onCancel).toHaveBeenCalledOnce();

    view.rerender(
      <SaveConfirm review={false} saving error={null} onCancel={onCancel} onConfirm={onConfirm} />,
    );
    expect(screen.getByText("Your pharmacy details will be saved.")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Cancel" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
  });
});
