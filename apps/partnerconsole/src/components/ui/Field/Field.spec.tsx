import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Text } from "@/components/ui/Text";
import { Field } from "./Field";

describe("Field", () => {
  it("shows the error instead of the hint", () => {
    render(
      <Field label="Phone" hint="10 digits" error="Required">
        <Text>control</Text>
      </Field>,
    );
    expect(screen.getByText("Phone")).toBeTruthy();
    expect(screen.getByText("Required")).toBeTruthy();
    expect(screen.queryByText("10 digits")).toBeNull();
  });

  it("applies tight and normal gap variants", () => {
    const { container, rerender } = render(
      <Field label="Phone" gap="tight">
        <Text>control</Text>
      </Field>,
    );
    expect(within(container).getByText("Phone").closest('[data-slot="field"]')?.className).toContain(
      "gap-1",
    );
    rerender(
      <Field label="Phone" gap="normal">
        <Text>control</Text>
      </Field>,
    );
    expect(within(container).getByText("Phone").closest('[data-slot="field"]')?.className).toContain(
      "gap-1.5",
    );
  });
});
