import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Center } from "./index";

describe("Center", () => {
  it("shows its children", () => {
    render(
      <Center>
        <p>Ready</p>
      </Center>,
    );
    expect(screen.getByText("Ready")).toBeTruthy();
  });
});
