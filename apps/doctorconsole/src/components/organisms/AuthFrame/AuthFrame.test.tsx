import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { AuthFrame } from "./index";

describe("AuthFrame", () => {
  it("shows the pitch and the form", () => {
    render(
      <AuthFrame>
        <p>Form</p>
      </AuthFrame>,
    );
    expect(screen.getByText("Form")).toBeTruthy();
    expect(screen.getByRole("heading", { name: /Run your clinic/ })).toBeTruthy();
    expect(screen.getByText("OTP, or a 4-digit PIN")).toBeTruthy();
    expect(screen.getByText("Staff roles under one master")).toBeTruthy();
  });
});
