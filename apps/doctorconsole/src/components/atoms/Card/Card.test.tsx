import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Card } from "./index";

describe("Card", () => {
  it("shows the title and body", () => {
    render(<Card title="The chair" body="Consultations open on this desk." />);
    expect(screen.getByRole("heading", { name: "The chair" })).toBeTruthy();
    expect(screen.getByText("Consultations open on this desk.")).toBeTruthy();
  });
});
