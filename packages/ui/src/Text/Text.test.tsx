import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Text } from "./Text";

describe("Text", () => {
  it("renders a paragraph", () => {
    render(<Text>Hello</Text>);
    expect(screen.getByText("Hello").tagName).toBe("P");
  });

  it("renders a span", () => {
    render(<Text as="span">Hello</Text>);
    expect(screen.getByText("Hello").tagName).toBe("SPAN");
  });

  it("renders as the child element", () => {
    render(
      <Text asChild>
        <span>Hello</span>
      </Text>,
    );
    expect(screen.getByText("Hello").getAttribute("data-slot")).toBe("text");
  });
});
