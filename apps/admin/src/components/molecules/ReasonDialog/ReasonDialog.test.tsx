import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { json, openPage, reasonCodes, serve } from "../../../../test-page";
import { ReasonDialog } from "./ReasonDialog";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

function open(answer: () => Response, error: string | null = null) {
  const onConfirm = vi.fn();
  serve(answer);
  openPage("/", {
    "/": (
      <ReasonDialog
        area="staff_removal"
        title="Sure?"
        confirm="Yes"
        busy={false}
        error={error}
        onClose={() => {}}
        onConfirm={onConfirm}
      >
        Text
      </ReasonDialog>
    ),
  });
  return onConfirm;
}

it("offers the reasons that the server lists for this action", async () => {
  const onConfirm = open(() => json(reasonCodes));
  const dialog = within(await screen.findByRole("dialog"));
  await dialog.findByRole("option", { name: "Suspected fraud" });
  fireEvent.change(dialog.getByLabelText("Reason"), { target: { value: "fraud" } });
  fireEvent.click(dialog.getByRole("button", { name: "Yes" }));
  expect(onConfirm).toHaveBeenCalledWith({ reasonCode: "fraud", note: "" });
});

it("says why the reasons did not load, and the failure of the action comes first", async () => {
  const onConfirm = open(() => json({ detail: "Reasons are down" }, 500));
  expect(await screen.findByText("Reasons are down")).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Yes" }));
  expect(onConfirm).not.toHaveBeenCalled();
  cleanup();
  open(() => json([]), "The action failed");
  expect(await screen.findByText("The action failed")).toBeTruthy();
});
