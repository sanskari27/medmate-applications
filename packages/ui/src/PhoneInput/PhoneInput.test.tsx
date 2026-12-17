import { fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { describe, expect, it } from "vitest";
import { PhoneInput } from "./PhoneInput";

function Harness({ initial = "" }: { initial?: string }) {
  const [value, setValue] = useState(initial);
  return <PhoneInput aria-label="Mobile" value={value} onChange={setValue} />;
}

describe("PhoneInput", () => {
  it("shows a fixed +91 and keeps only 10 digits", () => {
    render(<Harness />);
    const prefix = screen.getByText("+91");
    expect(prefix.getAttribute("aria-hidden")).toBe("true");
    expect(prefix.className).toContain("bg-wash");
    expect(prefix.className).toContain("border-r");
    const input = screen.getByRole("textbox", { name: "Mobile" }) as HTMLInputElement;
    expect(input.maxLength).toBe(10);
    expect(input.placeholder).toBe("98XXXXXXXX");
    expect(input.inputMode).toBe("numeric");
    expect(input.parentElement?.className).toContain("border-line");
    expect(input.parentElement?.className).not.toContain("gap-");
    fireEvent.change(input, { target: { value: "+91 98ab765432109" } });
    expect(input.value).toBe("9876543210");
  });

  it("shrinks the prefix when the field is small and disabled", () => {
    render(
      <PhoneInput
        aria-label="Mobile"
        value="9876543210"
        onChange={() => undefined}
        controlSize="sm"
        disabled
      />,
    );
    const prefix = screen.getByText("+91");
    expect(prefix.className).toContain("text-xs");
    expect(prefix.className).toContain("text-faint");
    expect((screen.getByRole("textbox", { name: "Mobile" }) as HTMLInputElement).disabled).toBe(
      true,
    );
  });

  it("shows the national number when the value already includes +91", () => {
    render(<Harness initial="+919876543210" />);
    expect((screen.getByRole("textbox", { name: "Mobile" }) as HTMLInputElement).value).toBe(
      "9876543210",
    );
  });
});
