import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Input } from "./Input";

describe("Input", () => {
  it("renders a text input", () => {
    render(<Input aria-label="Name" defaultValue="Ada" />);
    expect(screen.getByRole("textbox", { name: "Name" }).getAttribute("data-slot")).toBe("input");
  });
});
