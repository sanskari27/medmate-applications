import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Heading } from "./Heading";

describe("Heading", () => {
  it("uses the heading level", () => {
    render(<Heading level={1}>Medmate</Heading>);
    expect(screen.getByRole("heading", { level: 1 }).textContent).toBe("Medmate");
  });

  it("defaults to a second-level heading", () => {
    render(<Heading>Desk</Heading>);
    expect(screen.getByRole("heading", { level: 2 }).textContent).toBe("Desk");
  });

  it("uses the smaller heading levels", () => {
    render(<Heading level={4}>Room</Heading>);
    expect(screen.getByRole("heading", { level: 4 }).textContent).toBe("Room");
  });

  it("renders as the child element", () => {
    render(
      <Heading asChild>
        <h3>Desk</h3>
      </Heading>,
    );
    expect(screen.getByRole("heading", { level: 3 }).getAttribute("data-slot")).toBe("heading");
  });
});
