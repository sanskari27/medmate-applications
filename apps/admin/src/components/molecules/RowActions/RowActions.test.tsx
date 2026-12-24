import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { RowActions } from "./RowActions";

afterEach(cleanup);

// 04 rule 7
it("keeps a destructive button apart from the usual one", () => {
  render(
    <RowActions danger={<button type="button">Disable</button>}>
      <button type="button">Edit</button>
    </RowActions>,
  );
  const edit = screen.getByRole("button", { name: "Edit" });
  const apart = screen.getByRole("button", { name: "Disable" }).parentElement!;
  expect(apart).not.toBe(edit.parentElement);
  expect(apart.className).toContain("border-l");
  cleanup();
  render(<RowActions>Edit</RowActions>);
  expect(screen.getByText("Edit").childElementCount).toBe(0);
});
