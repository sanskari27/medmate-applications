import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Button } from "./Button";

describe("Button", () => {
  it("renders a disabled primary button", () => {
    render(
      <Button variant="primary" disabled>
        Save bill
      </Button>,
    );
    const button = screen.getByRole("button", { name: "Save bill" });
    expect(button.hasAttribute("disabled")).toBe(true);
    expect(button.className).toContain("bg-mid");
    expect(button.className).toContain("text-white");
  });

  it("keeps secondary label color at the default size", () => {
    render(<Button variant="secondary">Print</Button>);
    expect(screen.getByRole("button", { name: "Print" }).className).toContain("text-primary");
  });

  it("renders as the child element", () => {
    render(
      <Button asChild>
        <a href="#bill">Save bill</a>
      </Button>,
    );
    expect(screen.getByRole("link", { name: "Save bill" }).getAttribute("data-slot")).toBe(
      "button",
    );
  });
});
