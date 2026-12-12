import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { EmptyState } from "./EmptyState";

describe("EmptyState", () => {
  it("shows a compact empty state with an icon and a body", () => {
    render(<EmptyState title="Nothing here" />);
    expect(screen.getByText("Nothing here")).toBeTruthy();
    expect(screen.queryByText("Try another filter")).toBeNull();

    render(
      <EmptyState
        title="Nothing here"
        body="Try another filter"
        icon={<span>Icon</span>}
        compact
        className="extra"
      />,
    );
    expect(screen.getByText("Try another filter")).toBeTruthy();
    expect(screen.getByText("Icon")).toBeTruthy();
  });
});
