import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Ward } from "@/libs/utils/wardsUtils/model";
import { WardSetupModal } from "./WardSetupModal";

function ward(overrides: Partial<Ward> = {}): Ward {
  return {
    id: "w1",
    name: "Orthopaedic Ward",
    code: "ORT",
    floor: "3rd floor",
    category: "Surgical",
    beds: 4,
    sister: "Sr. Meena",
    dailyRate: "1000.00",
    bedsHeld: 1,
    underMaintenance: false,
    maintenanceNote: null,
    ...overrides,
  };
}

function renderModal(
  wards: Ward[],
  extra: Partial<{ canCreate: boolean; canUpdate: boolean; error: string | null }> = {},
) {
  cleanup();
  const onClose = vi.fn();
  const onCreate = vi.fn();
  const onUpdate = vi.fn();
  render(
    <WardSetupModal
      wards={wards}
      canCreate={extra.canCreate ?? true}
      canUpdate={extra.canUpdate ?? true}
      error={extra.error ?? null}
      onClose={onClose}
      onCreate={onCreate}
      onUpdate={onUpdate}
    />,
  );
  const dialog = within(screen.getByRole("dialog", { name: "Manage wards & beds" }));
  return { onClose, onCreate, onUpdate, dialog };
}

afterEach(cleanup);

describe("WardSetupModal", () => {
  it("creates a ward from an empty list and previews held beds", () => {
    const view = renderModal([], { error: "Code is taken" });
    expect(view.dialog.getByText("Code is taken")).toBeTruthy();
    expect(view.dialog.getByText("No wards yet")).toBeTruthy();
    fireEvent.change(view.dialog.getByLabelText("Bed capacity"), { target: { value: "0" } });
    expect(view.dialog.getByText("Add a capacity to preview bed labels.")).toBeTruthy();
    fireEvent.submit(document.getElementById("new-ward")!);
    expect(view.onCreate).not.toHaveBeenCalled();
    fireEvent.change(view.dialog.getByLabelText("Ward name"), { target: { value: "ICU" } });
    fireEvent.change(view.dialog.getByLabelText("Category"), { target: { value: "ICU" } });
    fireEvent.change(view.dialog.getByLabelText("Code / bed prefix"), { target: { value: "icu" } });
    fireEvent.change(view.dialog.getByLabelText("Floor"), { target: { value: "1" } });
    fireEvent.change(view.dialog.getByLabelText("Nurse in-charge"), {
      target: { value: "Sr. Ana" },
    });
    fireEvent.change(view.dialog.getByLabelText("Bed capacity"), { target: { value: "0" } });
    fireEvent.change(view.dialog.getByLabelText("Bed capacity"), { target: { value: "12" } });
    fireEvent.change(view.dialog.getByLabelText("Beds held"), { target: { value: "3" } });
    fireEvent.change(view.dialog.getByLabelText("Daily rate"), { target: { value: "2500" } });
    expect(view.dialog.getByText("+3")).toBeTruthy();
    expect(
      view.dialog.getByText("The last 3 beds are held and stay off the free list."),
    ).toBeTruthy();
    fireEvent.click(view.dialog.getByRole("checkbox", { name: /Under maintenance/ }));
    fireEvent.change(view.dialog.getByLabelText("Maintenance note"), {
      target: { value: "Painting" },
    });
    fireEvent.click(view.dialog.getByRole("button", { name: "Add ward" }));
    expect(view.onCreate).toHaveBeenCalledWith(
      expect.objectContaining({
        name: "ICU",
        code: "ICU",
        category: "ICU",
        beds: 12,
        bedsHeld: 3,
        underMaintenance: true,
        maintenanceNote: "Painting",
      }),
    );
    expect((view.dialog.getByLabelText("Ward name") as HTMLInputElement).value).toBe("");
    fireEvent.change(view.dialog.getByLabelText("Beds held"), { target: { value: "1" } });
    fireEvent.change(view.dialog.getByLabelText("Bed capacity"), { target: { value: "4" } });
    fireEvent.change(view.dialog.getByLabelText("Ward name"), { target: { value: "Side" } });
    fireEvent.change(view.dialog.getByLabelText("Code / bed prefix"), { target: { value: "S" } });
    expect(view.dialog.getByText("The last bed is held and stays off the free list.")).toBeTruthy();
    fireEvent.click(view.dialog.getByRole("button", { name: "Done" }));
    expect(view.onClose).toHaveBeenCalled();
  });

  it("commits edits on blur and keeps a read-only ward as text", () => {
    const rows = [
      ward(),
      ward({
        id: "w2",
        name: "Quiet",
        code: "Q",
        floor: null,
        sister: null,
        category: "General",
        beds: 2,
        bedsHeld: 0,
        underMaintenance: true,
        maintenanceNote: "Closed",
      }),
    ];
    const view = renderModal(rows);
    expect(view.dialog.getByText("Edits save when you leave a field.")).toBeTruthy();
    const name = view.dialog.getByLabelText("Ward name");
    fireEvent.change(name, { target: { value: "Orthopaedic Ward" } });
    fireEvent.blur(name);
    expect(view.onUpdate).not.toHaveBeenCalled();
    fireEvent.change(name, { target: { value: "Ortho" } });
    fireEvent.blur(name);
    fireEvent.change(view.dialog.getByLabelText("Category"), { target: { value: "Private" } });
    const code = view.dialog.getByLabelText("Code / bed prefix");
    fireEvent.change(code, { target: { value: "or" } });
    fireEvent.blur(code);
    const floor = view.dialog.getByLabelText("Floor");
    fireEvent.change(floor, { target: { value: "" } });
    fireEvent.blur(floor);
    const sister = view.dialog.getByLabelText("Nurse in-charge");
    fireEvent.change(sister, { target: { value: "Sr. New" } });
    fireEvent.blur(sister);
    fireEvent.change(sister, { target: { value: "" } });
    fireEvent.blur(sister);
    expect(view.onUpdate).toHaveBeenCalledWith("w1", { sister: null });
    fireEvent.change(view.dialog.getByLabelText("Bed capacity"), { target: { value: "6" } });
    fireEvent.blur(view.dialog.getByLabelText("Bed capacity"));
    fireEvent.change(view.dialog.getByLabelText("Beds held"), { target: { value: "2" } });
    fireEvent.blur(view.dialog.getByLabelText("Beds held"));
    fireEvent.change(view.dialog.getByLabelText("Daily rate"), { target: { value: "800" } });
    fireEvent.blur(view.dialog.getByLabelText("Daily rate"));
    fireEvent.click(view.dialog.getByRole("checkbox", { name: /Under maintenance/ }));
    expect(view.onUpdate).toHaveBeenCalledWith("w1", { name: "Ortho" });
    expect(view.onUpdate).toHaveBeenCalledWith("w1", { floor: null });
    expect(view.onUpdate).toHaveBeenCalledWith("w1", { code: "OR" });
    expect(view.onUpdate).toHaveBeenCalledWith("w1", { underMaintenance: true });
    fireEvent.click(view.dialog.getByRole("button", { name: /Quiet/ }));
    expect((view.dialog.getByLabelText("Maintenance note") as HTMLInputElement).value).toBe(
      "Closed",
    );
    const note = view.dialog.getByLabelText("Maintenance note");
    fireEvent.change(note, { target: { value: "Closed" } });
    fireEvent.blur(note);
    fireEvent.change(note, { target: { value: "Painting" } });
    fireEvent.blur(note);
    fireEvent.change(note, { target: { value: "   " } });
    fireEvent.blur(note);
    expect(view.onUpdate).toHaveBeenCalledWith("w2", { maintenanceNote: "Painting" });
    expect(view.onUpdate).toHaveBeenCalledWith("w2", { maintenanceNote: null });
    fireEvent.click(view.dialog.getByRole("button", { name: "New ward" }));
    expect(view.dialog.getByText("Add a ward")).toBeTruthy();
    const reader = renderModal(rows, { canCreate: false, canUpdate: false });
    expect(reader.dialog.queryByText("Edits save when you leave a field.")).toBeNull();
    expect(reader.dialog.queryByRole("button", { name: "New ward" })).toBeNull();
    fireEvent.click(reader.dialog.getByRole("button", { name: /Quiet/ }));
    expect(reader.dialog.getAllByText("—").length).toBeGreaterThan(0);
    expect(reader.dialog.getByText("Closed")).toBeTruthy();
    const blank = renderModal(
      [ward({ floor: null, sister: null, underMaintenance: true, maintenanceNote: null })],
      { canCreate: false, canUpdate: false },
    );
    expect(blank.dialog.getByText("No note")).toBeTruthy();
    const none = renderModal([], { canCreate: false, canUpdate: false });
    expect(none.dialog.getByText("No wards to edit.")).toBeTruthy();
    expect(none.dialog.getByText("No wards yet")).toBeTruthy();
  });
});
