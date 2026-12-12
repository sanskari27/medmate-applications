import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Department } from "@/libs/utils/departmentsUtils/model";
import { DepartmentForm } from "./DepartmentForm";

const departments: Department[] = [
  {
    id: "med",
    name: "Medicine",
    code: "MED",
    description: null,
    isActive: true,
    displayOrder: 1,
    parent: null,
  },
  {
    id: "card",
    name: "Cardiology",
    code: "CARD",
    description: "Heart",
    isActive: false,
    displayOrder: 2,
    parent: { id: "med", name: "Medicine", code: "MED" },
  },
];

function renderForm(department: Department | null, saving = false, error: string | null = null) {
  const onClose = vi.fn();
  const onSave = vi.fn();
  render(
    <DepartmentForm
      department={department}
      departments={departments}
      saving={saving}
      error={error}
      onClose={onClose}
      onSave={onSave}
    />,
  );
  return { onClose, onSave, dialog: within(screen.getByRole("dialog")) };
}

afterEach(cleanup);

describe("DepartmentForm", () => {
  it("blocks an empty department, then saves a complete one", () => {
    const { onSave, onClose, dialog } = renderForm(null, false, "Code is taken");
    expect(dialog.getByRole("alert").textContent).toBe("Code is taken");
    const form = dialog.getByRole("button", { name: "Save department" }).closest("form")!;
    fireEvent.submit(form);
    expect(onSave).not.toHaveBeenCalled();
    fireEvent.change(dialog.getByLabelText("Name *"), { target: { value: "Neurology" } });
    fireEvent.change(dialog.getByLabelText("Code *"), { target: { value: "NEUR" } });
    fireEvent.change(dialog.getByLabelText("Description"), { target: { value: "Brain" } });
    fireEvent.change(dialog.getByLabelText("Parent"), { target: { value: "med" } });
    fireEvent.change(dialog.getByLabelText("Display order *"), { target: { value: "3" } });
    fireEvent.change(dialog.getByLabelText("Active"), { target: { value: "inactive" } });
    fireEvent.change(dialog.getByLabelText("Active"), { target: { value: "active" } });
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    fireEvent.click(dialog.getByRole("button", { name: "Save department" }));
    expect(onSave.mock.calls[0][0]).toMatchObject({
      name: "Neurology",
      code: "NEUR",
      parentDepartmentId: "med",
      isActive: true,
    });
  });

  it("edits a department and ignores a save that is already running", () => {
    const { onSave, onClose, dialog } = renderForm(departments[1], true);
    expect(dialog.getByRole("button", { name: "Save department" })).toHaveProperty(
      "disabled",
      true,
    );
    fireEvent.submit(dialog.getByRole("button", { name: "Save department" }).closest("form")!);
    expect(onSave).not.toHaveBeenCalled();
    fireEvent.click(dialog.getByRole("button", { name: "Cancel" }));
    fireEvent.click(dialog.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledTimes(2);
  });
});
