import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Trust } from "./index";

describe("Trust", () => {
  it("shows the label", () => {
    render(<Trust label="OTP, or a 4-digit PIN" />);
    expect(screen.getByText("OTP, or a 4-digit PIN")).toBeTruthy();
  });
});
