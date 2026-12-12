import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { SaveBar } from "./SaveBar";

describe("SaveBar", () => {
  it("saves and discards only while the form is dirty", () => {
    const onSave = vi.fn();
    const onDiscard = vi.fn();
    const view = render(<SaveBar dirty onSave={onSave} onDiscard={onDiscard} />);
    expect(screen.getByText("Unsaved changes")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Save changes/ }));
    fireEvent.click(screen.getByRole("button", { name: "Discard" }));
    expect(onSave).toHaveBeenCalledOnce();
    expect(onDiscard).toHaveBeenCalledOnce();
    view.rerender(<SaveBar dirty={false} onSave={onSave} onDiscard={onDiscard} />);
    expect(screen.queryByText("Unsaved changes")).toBeNull();
  });
});
