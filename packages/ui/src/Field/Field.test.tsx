import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Field } from "./Field";

describe("Field", () => {
  it("shows the error instead of the hint", () => {
    render(
      <Field label="Phone" hint="Include the code" error="Enter a phone number">
        <input aria-label="Phone" />
      </Field>,
    );
    expect(screen.getByRole("alert").textContent).toBe("Enter a phone number");
    expect(screen.queryByText("Include the code")).toBeNull();
  });

  it("shows the hint when there is no error", () => {
    render(
      <Field label="Phone" hint="Include the code">
        <input aria-label="Phone" />
      </Field>,
    );
    expect(screen.getByText("Include the code")).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("renders the label and control without a hint", () => {
    render(
      <Field label="Phone">
        <input aria-label="Phone" />
      </Field>,
    );
    expect(screen.getByLabelText("Phone")).toBeTruthy();
  });
});
