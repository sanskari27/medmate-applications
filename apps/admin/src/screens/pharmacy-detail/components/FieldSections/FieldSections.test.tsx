import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { FieldSections } from "./FieldSections";

describe("FieldSections", () => {
  it("renders a section title", () => {
    render(
      <FieldSections sections={[{ title: "Owner", rows: [{ label: "Phone", value: "999" }] }]} />,
    );
    expect(screen.getByRole("heading", { name: "Owner" })).toBeTruthy();
    expect(screen.getByText("999")).toBeTruthy();
  });
});
