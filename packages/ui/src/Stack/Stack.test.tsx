import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Stack } from "./Stack";

describe("Stack", () => {
  it("renders a flex column", () => {
    render(<Stack>Row</Stack>);
    expect(screen.getByText("Row").className).toContain("flex-col");
  });

  it("renders as the child element", () => {
    render(
      <Stack asChild>
        <section>Row</section>
      </Stack>,
    );
    expect(screen.getByText("Row").tagName).toBe("SECTION");
  });
});
