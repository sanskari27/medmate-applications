import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { EmptyState } from "./EmptyState";

afterEach(cleanup);

describe("EmptyState", () => {
  it("renders the title, the body and an action", () => {
    render(<EmptyState title="Nothing here" body="Try another filter." />);
    expect(screen.getByRole("heading", { name: "Nothing here" })).toBeTruthy();
    expect(screen.getByText("Try another filter.")).toBeTruthy();
    render(<EmptyState title="No FAQs" body="" action={<button type="button">Add</button>} />);
    expect(screen.getByRole("button", { name: "Add" })).toBeTruthy();
  });
});
