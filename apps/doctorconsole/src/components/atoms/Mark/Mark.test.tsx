import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Mark } from "./index";

describe("Mark", () => {
  it("draws the clinic mark", () => {
    const { container } = render(<Mark />);
    expect(container.querySelector("svg")).toBeTruthy();
  });
});
