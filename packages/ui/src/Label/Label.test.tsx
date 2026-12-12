import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Label } from "./Label";

describe("Label", () => {
  it("names its control", () => {
    render(<Label htmlFor="phone">Phone</Label>);
    expect(screen.getByText("Phone").getAttribute("for")).toBe("phone");
  });
});
