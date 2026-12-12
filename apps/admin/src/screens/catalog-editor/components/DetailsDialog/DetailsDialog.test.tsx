import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { DetailsDialog } from "./DetailsDialog";

describe("DetailsDialog", () => {
  it("renders its children", async () => {
    render(
      <DetailsDialog onClose={() => {}}>
        <p>Shelf notes</p>
      </DetailsDialog>,
    );
    expect(await screen.findByText("Shelf notes")).toBeTruthy();
  });
});
