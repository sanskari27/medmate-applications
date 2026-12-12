import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { RowDialog } from "./RowDialog";

afterEach(() => {
  cleanup();
});

describe("RowDialog", () => {
  it("renders the row title", async () => {
    render(
      <RowDialog
        title="Add category"
        list={{ key: "categories", label: "Categories", shape: "text" }}
        initial={{}}
        mode="add"
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Add category" })).toBeTruthy();
  });

  it("edits a text row and an object row", () => {
    const onSave = vi.fn();
    const hidden = { hidden: true } as never;
    const text = render(
      <RowDialog
        title="Edit use"
        list={{ key: "uses", label: "Uses", shape: "text" }}
        initial={{ value: "Pain" }}
        mode="edit"
        onClose={() => {}}
        onSave={onSave}
      />,
    );
    fireEvent.change(screen.getByLabelText("Use *", hidden), { target: { value: "Fever" } });
    fireEvent.submit(document.querySelector("form")!);
    expect(onSave).toHaveBeenCalledWith({ value: "Fever" });
    text.unmount();
    cleanup();

    render(
      <RowDialog
        title="Add fact"
        list={{
          key: "facts",
          label: "Facts",
          shape: "object",
          columns: [
            { key: "label", label: "Label", required: true },
            { key: "detail", label: "Detail" },
            { key: "amount", label: "Amount", numeric: true },
          ],
        }}
        initial={{ label: "Dose" }}
        mode="add"
        onClose={() => {}}
        onSave={onSave}
      />,
    );
    fireEvent.change(screen.getByLabelText("Label *", hidden), { target: { value: "Dose 2" } });
    fireEvent.change(screen.getByLabelText("Detail", hidden), { target: { value: "With food" } });
    fireEvent.change(screen.getByLabelText("Amount", hidden), { target: { value: "5" } });
    fireEvent.submit(document.querySelector("form")!);
    expect(onSave).toHaveBeenCalledWith({ label: "Dose 2", detail: "With food", amount: "5" });
  });
});
