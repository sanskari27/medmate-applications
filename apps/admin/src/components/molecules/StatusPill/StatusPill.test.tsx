import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { StatusPill } from "./StatusPill";

describe("StatusPill", () => {
  it("labels an order status", () => {
    render(<StatusPill status="placed" />);
    expect(screen.getByText("Placed")).toBeTruthy();
  });
});
