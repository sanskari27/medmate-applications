import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Arrow } from "./index";

describe("Arrow", () => {
  it("draws the forward icon", () => {
    const { container } = render(<Arrow />);
    expect(container.querySelector("svg")).toBeTruthy();
  });
});
