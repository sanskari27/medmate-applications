import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { SaveBar } from "./SaveBar";

afterEach(cleanup);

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

  it("keeps Save off while PAN is missing", () => {
    const onSave = vi.fn();
    render(
      <SaveBar
        dirty
        problem="Enter a 10-character PAN, such as ABCDE1234F."
        onSave={onSave}
        onDiscard={() => undefined}
      />,
    );
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a 10-character PAN, such as ABCDE1234F.",
    );
    expect(
      (screen.getByRole("button", { name: /Save changes/ }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: /Save changes/ }));
    expect(onSave).not.toHaveBeenCalled();
  });
});
