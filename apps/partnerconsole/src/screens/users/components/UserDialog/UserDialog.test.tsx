import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { StaffMember } from "@/libs/utils/usersUtils/catalog";
import { UserDialog } from "./UserDialog";

const member: StaffMember = {
  id: "staff-1",
  phone: "+919811111108",
  displayName: "Counter",
  permissions: ["users:read", "not-a-key"],
  disabled: false,
  pinSet: true,
};

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("UserDialog", () => {
  it("scrolls the pin error into view", () => {
    Element.prototype.scrollIntoView = () => undefined;
    render(
      <UserDialog
        member={null}
        saving={false}
        error={null}
        revealedPin={null}
        onClose={() => undefined}
        onSave={() => undefined}
      />,
    );
    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: "Priya" } });
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9876543210" } });
    fireEvent.change(screen.getByLabelText("4-digit PIN"), { target: { value: "12" } });
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));
    expect(screen.getAllByText("Enter a 4-digit PIN using numbers only.").length).toBeGreaterThan(
      0,
    );
  });

  it("blocks a bad form, then saves and copies a pin", () => {
    const onClose = vi.fn();
    const onSave = vi.fn();
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal("navigator", { clipboard: { writeText } });
    const view = render(
      <UserDialog
        member={null}
        saving={false}
        error={null}
        revealedPin={null}
        onClose={onClose}
        onSave={onSave}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));
    expect(
      screen.getAllByText("Enter a display name of 80 characters or fewer.").length,
    ).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: "A".repeat(81) } });
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "12345abc" } });
    fireEvent.change(screen.getByLabelText("4-digit PIN"), { target: { value: "12ab" } });
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));
    expect(
      screen.getAllByText("Enter a display name of 80 characters or fewer.").length,
    ).toBeGreaterThan(0);

    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: "  Priya  " } });
    fireEvent.change(screen.getByLabelText("Mobile number"), { target: { value: "9876543210" } });
    fireEvent.change(screen.getByLabelText("4-digit PIN"), { target: { value: "1357" } });
    fireEvent.click(screen.getByRole("button", { name: "Select all" }));
    fireEvent.click(screen.getByRole("button", { name: "Clear" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Billing Read" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Billing Read" }));
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));
    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining({ displayName: "Priya", phone: "9876543210", pin: "1357" }),
    );
    fireEvent.click(screen.getByRole("dialog", { name: "Add team member" }));
    fireEvent.click(screen.getByRole("dialog", { name: "Add team member" }).parentElement!);
    expect(onClose).toHaveBeenCalled();

    view.unmount();
    render(
      <UserDialog
        member={member}
        saving={false}
        error="Could not save this user"
        revealedPin={null}
        onClose={onClose}
        onSave={onSave}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining({ pin: "", displayName: "Counter" }),
    );
    expect(screen.getByText("Could not save this user")).toBeTruthy();

    cleanup();
    render(
      <UserDialog
        member={member}
        saving={false}
        error={null}
        revealedPin="1357"
        onClose={onClose}
        onSave={onSave}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Copy PIN" }));
    expect(writeText).toHaveBeenCalledWith("1357");
    fireEvent.click(screen.getByRole("button", { name: "Done" }));
    vi.unstubAllGlobals();
  });

  it("skips the clipboard when the browser has none", () => {
    const onClose = vi.fn();
    vi.stubGlobal("navigator", {});
    render(
      <UserDialog
        member={member}
        saving={false}
        error={null}
        revealedPin="2468"
        onClose={onClose}
        onSave={() => undefined}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Copy PIN" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
    vi.unstubAllGlobals();
  });
});
