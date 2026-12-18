import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { AmountInput } from "./AmountInput";
import { amountShakeClass } from "./amountShakeClass";

describe("amountShakeClass", () => {
  it("is off until a refuse, then replays on even and odd ticks", () => {
    expect(amountShakeClass()).toBeUndefined();
    expect(amountShakeClass(false)).toBeUndefined();
    expect(amountShakeClass(0)).toBeUndefined();
    expect(amountShakeClass(true)).toContain("pd-shake-odd");
    expect(amountShakeClass(1)).toContain("pd-shake-odd");
    expect(amountShakeClass(2)).toContain("pd-shake-even");
    expect(amountShakeClass(true)).toContain("focus:border-rose");
  });
});

describe("AmountInput", () => {
  it("defaults to decimal and shakes on error without dropping a custom invalid flag", () => {
    const { rerender } = render(<AmountInput aria-label="Percent" />);
    const field = screen.getByRole("textbox", { name: "Percent" });
    expect(field.getAttribute("inputmode")).toBe("decimal");
    expect(field.getAttribute("aria-invalid")).toBeNull();
    expect(field.className).not.toContain("pd-shake");
    rerender(<AmountInput aria-label="Percent" shakeOnError />);
    expect(field.getAttribute("aria-invalid")).toBe("true");
    expect(field.className).toContain("pd-shake-odd");
    expect(field.className).toContain("focus:border-rose");
    rerender(<AmountInput aria-label="Percent" shakeOnError={2} />);
    expect(field.className).toContain("pd-shake-even");
    rerender(<AmountInput aria-label="Percent" shakeOnError aria-invalid={false} />);
    expect(field.getAttribute("aria-invalid")).toBe("false");
    rerender(<AmountInput aria-label="Percent" shakeOnError className="focus:border-mid" />);
    expect(field.className).toContain("focus:border-rose");
  });
});
