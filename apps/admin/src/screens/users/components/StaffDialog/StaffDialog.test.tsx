import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { StaffDialog } from "./StaffDialog";

afterEach(() => {
  cleanup();
});

describe("StaffDialog", () => {
  it("renders a new staff form", async () => {
    render(
      <StaffDialog
        member={null}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Add user" })).toBeTruthy();
  });

  it("validates a new user, saves an edit, and closes without a dialog method", () => {
    const onSave = vi.fn();
    const onClose = vi.fn();
    const hidden = { hidden: true } as never;
    const view = render(
      <StaffDialog
        member={null}
        saving={false}
        error="Saved failed"
        onClose={onClose}
        onSave={onSave}
      />,
    );
    fireEvent.submit(document.querySelector("form")!);
    expect(screen.getByText("Display name is required", hidden)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Name", hidden), {
      target: { value: "a".repeat(81) },
    });
    fireEvent.submit(document.querySelector("form")!);
    fireEvent.change(screen.getByLabelText("Name", hidden), { target: { value: "  Ada  " } });
    fireEvent.submit(document.querySelector("form")!);
    expect(screen.getByText("Enter an Indian mobile number", hidden)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Mobile", hidden), { target: { value: "9886012345" } });
    fireEvent.submit(document.querySelector("form")!);
    expect(screen.getByText("Choose a staff subtype", hidden)).toBeTruthy();
    const role = screen.getAllByRole("checkbox", { hidden: true } as never)[0]!;
    fireEvent.click(role);
    fireEvent.click(role);
    fireEvent.click(role);
    fireEvent.submit(document.querySelector("form")!);
    expect(onSave).toHaveBeenCalled();
    view.unmount();
    cleanup();

    const member = {
      id: "1",
      phone: "+919886012345",
      displayName: "Ada",
      subtypes: ["support"],
    };
    render(
      <StaffDialog
        member={member as never}
        saving={false}
        error={null}
        onClose={onClose}
        onSave={onSave}
      />,
    );
    const dialog = document.querySelector("dialog")!;
    dialog.close = vi.fn();
    Object.defineProperty(dialog, "open", { configurable: true, get: () => false });
    fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true } as never));
    onClose.mockClear();
    Object.defineProperty(dialog, "open", { configurable: true, get: () => true });
    fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true } as never));
    expect(onClose).toHaveBeenCalled();
    delete (dialog as { close?: () => void }).close;
    fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true } as never));
  });
});
