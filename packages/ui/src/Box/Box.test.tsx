import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Box } from "./Box";

describe("Box", () => {
  it("renders its children", () => {
    render(<Box>Shelf</Box>);
    expect(screen.getByText("Shelf").getAttribute("data-slot")).toBe("box");
  });

  it("renders as the child element", () => {
    render(
      <Box asChild>
        <section>Shelf</section>
      </Box>,
    );
    expect(screen.getByText("Shelf").tagName).toBe("SECTION");
  });
});
