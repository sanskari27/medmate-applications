import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { useState } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ActionDialog } from "./ActionDialog";

afterEach(cleanup);

function show(props: Partial<Parameters<typeof ActionDialog>[0]> = {}) {
  const calls = { onConfirm: vi.fn(), onClose: vi.fn() };
  render(
    <ActionDialog
      title="Cancel this order?"
      confirm="Cancel order"
      busy={false}
      error={null}
      {...calls}
      {...props}
    >
      {props.children ?? "Ria gets back ₹58.00."}
    </ActionDialog>,
  );
  return calls;
}
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name, hidden: true }));

describe("ActionDialog", () => {
  it("needs a reason, puts the cursor there and says so", async () => {
    const { onConfirm } = show({ tone: "danger", reason: { limit: 240 } });
    await waitFor(() => expect(document.querySelector("dialog")!.hasAttribute("open")).toBe(true));
    const reason = screen.getByRole("textbox", { name: "Reason", hidden: true });
    expect(screen.getByText("Up to 240 characters.")).toBeTruthy();
    press("Cancel order");
    expect(onConfirm).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(reason);
    expect(screen.getByText("Write the reason first.").getAttribute("role")).toBe("alert");
    fireEvent.change(reason, { target: { value: " Shop closed " } });
    expect(screen.queryByText("Write the reason first.")).toBeNull();
    press("Cancel order");
    expect(onConfirm).toHaveBeenCalledWith("Shop closed");
  });

  // 03, "Reason codes"
  it("needs a reason from the list, and a note only for Other", async () => {
    const { onConfirm } = show({
      reason: {
        label: "Note",
        limit: 500,
        codes: [
          { code: "fraud", label: "Suspected fraud", told: null },
          { code: "other", label: "Other", told: null },
        ],
      },
    });
    await waitFor(() => expect(document.querySelector("dialog")!.hasAttribute("open")).toBe(true));
    const list = screen.getByRole("combobox", { name: "Reason", hidden: true });
    const note = screen.getByRole("textbox", { name: "Note", hidden: true });
    press("Cancel order");
    expect(screen.getByText("Choose a reason first.").getAttribute("role")).toBe("alert");
    expect(document.activeElement).toBe(list);
    fireEvent.change(list, { target: { value: "other" } });
    expect(screen.queryByText("Choose a reason first.")).toBeNull();
    fireEvent.change(note, { target: { value: "  too few  " } });
    press("Cancel order");
    expect(screen.getByText("Explain the reason with at least 10 characters.")).toBeTruthy();
    expect(onConfirm).not.toHaveBeenCalled();
    fireEvent.change(note, { target: { value: " The shop burned down " } });
    press("Cancel order");
    expect(onConfirm).toHaveBeenLastCalledWith("The shop burned down", "other");
    fireEvent.change(list, { target: { value: "fraud" } });
    fireEvent.change(note, { target: { value: "" } });
    press("Cancel order");
    expect(onConfirm).toHaveBeenLastCalledWith("", "fraud");
  });

  it("confirms without a reason, and says who must approve", () => {
    const { onConfirm, onClose } = show({ secondPerson: "An admin must approve this." });
    expect(screen.getByText("An admin must approve this.")).toBeTruthy();
    press("Cancel order");
    expect(onConfirm).toHaveBeenCalledWith("");
    press("Go back");
    expect(onClose).toHaveBeenCalled();
  });

  it("cannot be sent twice or closed while the request runs, and announces a failure", () => {
    const { onConfirm, onClose } = show({
      busy: true,
      error: "Already delivered",
      reason: { label: "Rejection reason", hint: "The customer reads this.", limit: 9 },
    });
    expect(screen.getByText("The customer reads this.")).toBeTruthy();
    press("Cancel order");
    press("Go back");
    const cancel = new Event("cancel", { cancelable: true });
    document.querySelector("dialog")!.dispatchEvent(cancel);
    expect(cancel.defaultPrevented).toBe(true);
    expect(onConfirm).not.toHaveBeenCalled();
    expect(onClose).not.toHaveBeenCalled();
    expect(screen.getByText("Already delivered").closest("[role=alert]")).toBeTruthy();
  });

  // 04 AC-8
  it("gives the focus back to the button, or to the page when the button is gone", async () => {
    function Harness({ stays }: { stays: boolean }) {
      const [open, setOpen] = useState(false);
      const [gone, setGone] = useState(false);
      return (
        <main id="content" tabIndex={-1}>
          {gone ? null : (
            <button type="button" onClick={() => setOpen(true)}>
              Open
            </button>
          )}
          {open ? (
            <ActionDialog
              title="Sure?"
              confirm="Yes"
              busy={false}
              error={null}
              onClose={() => setOpen(false)}
              onConfirm={() => {
                setOpen(false);
                setGone(!stays);
              }}
            >
              Text
            </ActionDialog>
          ) : null}
        </main>
      );
    }
    for (const stays of [true, false]) {
      render(<Harness stays={stays} />);
      const opener = screen.getByRole("button", { name: "Open" });
      opener.focus();
      fireEvent.click(opener);
      const yes = screen.getByRole("button", { name: "Yes", hidden: true });
      yes.focus();
      fireEvent.click(yes);
      const target = stays ? opener : screen.getByRole("main");
      await waitFor(() => expect(document.activeElement).toBe(target));
      cleanup();
    }
  });

  it("confirms only with its button, so Enter in a field sends nothing", () => {
    const { onConfirm } = show({ children: <input aria-label="Amount" /> });
    const field = screen.getByLabelText("Amount") as HTMLInputElement;
    // Enter submits the form of a field. Without a form there is nothing to submit.
    expect(field.form).toBeNull();
    fireEvent.keyDown(field, { key: "Enter" });
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it("reads out what will happen together with the question", () => {
    show();
    const dialog = document.querySelector("dialog")!;
    const text = document.getElementById(dialog.getAttribute("aria-describedby")!)!;
    expect(text.textContent).toBe("Ria gets back ₹58.00.");
  });
});
