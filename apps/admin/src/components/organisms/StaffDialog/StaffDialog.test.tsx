import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { StaffRow } from "@/libs/utils/users/model";
import { StaffDialog } from "./StaffDialog";

afterEach(() => {
  cleanup();
});

const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
const tick = (name: string) => fireEvent.click(screen.getByRole("checkbox", { name }));

const member = {
  id: "1",
  accountType: "admin",
  displayName: null,
  roles: [],
} as unknown as StaffRow;

describe("StaffDialog", () => {
  // 01 ACC-2
  it("asks for a name, a mobile, an email address and a role", async () => {
    const onSave = vi.fn();
    render(
      <StaffDialog kind="person" saving={false} error={null} onClose={() => {}} onSave={onSave} />,
    );
    await screen.findByRole("dialog");
    // Enter in a field submits its form. Rights change only with the button, so there is none.
    expect((screen.getByLabelText("Name") as HTMLInputElement).form).toBeNull();
    for (const wanted of [
      "Write the name",
      "Enter an Indian mobile number",
      "Enter an email address",
      "Choose a role",
    ]) {
      press("Add person");
      expect(screen.getByText(wanted)).toBeTruthy();
      if (wanted === "Write the name") type("Name", " Ada ");
      if (wanted === "Enter an Indian mobile number") type("Mobile", "9886012345");
      if (wanted === "Enter an email address") type("Email address", " ada@shop.in ");
    }
    tick("Sales");
    tick("Finance");
    tick("Sales");
    press("Add person");
    expect(onSave).toHaveBeenCalledWith({
      displayName: "Ada",
      phone: "9886012345",
      email: "ada@shop.in",
      subtypes: ["finance"],
      reason: "",
      rolesChanged: true,
    });
  });

  // 01 ACC-6
  it("asks why an admin is needed, and offers no roles", async () => {
    const onSave = vi.fn();
    render(
      <StaffDialog kind="admin" saving={false} error="Nope" onClose={() => {}} onSave={onSave} />,
    );
    await screen.findByRole("dialog");
    expect(screen.getByText(/created after 24 hours/)).toBeTruthy();
    expect(screen.getByText("Nope")).toBeTruthy();
    expect(screen.queryByRole("checkbox")).toBeNull();
    type("Name", "Ada");
    type("Mobile", "9886012345");
    type("Email address", "ada@shop.in");
    press("Ask to add admin");
    expect(screen.getByText("Write why this admin is needed")).toBeTruthy();
    type("Reason", "Second founder");
    press("Ask to add admin");
    expect(onSave).toHaveBeenCalledOnce();
  });

  it("changes an admin only between pharmacist and not, and does not close while saving", async () => {
    const onClose = vi.fn();
    const onSave = vi.fn();
    const view = render(
      <StaffDialog
        member={member}
        kind="admin"
        saving={false}
        error={null}
        onClose={onClose}
        onSave={onSave}
      />,
    );
    expect(
      await screen.findByRole("heading", { name: "Change roles of this person" }),
    ).toBeTruthy();
    expect(screen.getAllByRole("checkbox")).toHaveLength(1);
    type("Name", "Ada");
    tick("Pharmacist");
    type("Reason", "Registered");
    press("Save roles");
    expect(onSave).toHaveBeenCalledOnce();
    press("Cancel");
    expect(onClose).toHaveBeenCalledOnce();
    view.rerender(
      <StaffDialog
        member={member}
        kind="admin"
        saving
        error={null}
        onClose={onClose}
        onSave={onSave}
      />,
    );
    press("Cancel");
    press("Save roles");
    expect(onClose).toHaveBeenCalledOnce();
    expect(onSave).toHaveBeenCalledOnce();
  });
});
