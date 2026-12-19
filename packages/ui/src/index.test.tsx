import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import {
  Box,
  Button,
  CardLine,
  ConfirmDialog,
  DataTable,
  DateFields,
  Field,
  FilterChip,
  FitText,
  Heading,
  AmountInput,
  amountShakeClass,
  Input,
  Label,
  LoadingState,
  Modal,
  OtpInput,
  PhoneInput,
  phoneDigits,
  Select,
  Stack,
  Switch,
  Text,
  Toggle,
  boxVariants,
  buttonVariants,
  cn,
  headingVariants,
  inputVariants,
  labelVariants,
  placeDigits,
  stackVariants,
  textVariants,
} from "./index";

describe("public exports", () => {
  it("loads every entry", () => {
    expect(cn("p-2", "p-4")).toBe("p-4");
    expect(phoneDigits("+919876543210")).toBe("9876543210");
    expect(placeDigits("1", 4, 1, "2").value).toBe("12");
    expect(boxVariants({ display: "flex" })).toContain("flex");
    expect(buttonVariants({ variant: "ghost" })).toContain("bg-paper");
    expect(headingVariants({ level: 4 })).toContain("text-sm");
    expect(inputVariants({ variant: "plain" })).toContain("border-0");
    expect(labelVariants({ size: "sm" })).toContain("text-xs");
    expect(stackVariants({ direction: "row" })).toContain("flex-row");
    expect(textVariants({ variant: "muted", as: "span" })).toContain("text-muted");
    render(<LoadingState />);
    expect(screen.getByRole("status").textContent).toBe("Loading…");
    expect(Box).toBeTypeOf("function");
    expect(Button).toBeTypeOf("function");
    expect(CardLine).toBeTypeOf("function");
    expect(ConfirmDialog).toBeTypeOf("function");
    expect(DataTable).toBeTypeOf("function");
    expect(DateFields).toBeTypeOf("function");
    expect(Field).toBeTypeOf("function");
    expect(FilterChip).toBeTypeOf("function");
    expect(FitText).toBeTypeOf("function");
    expect(Heading).toBeTypeOf("function");
    expect(AmountInput).toBeTypeOf("function");
    expect(amountShakeClass(true)).toContain("pd-shake-odd");
    expect(Input).toBeTypeOf("function");
    expect(Label).toBeTypeOf("function");
    expect(Modal).toBeTypeOf("function");
    expect(OtpInput).toBeTypeOf("function");
    expect(PhoneInput).toBeTypeOf("function");
    expect(Select).toBeTypeOf("function");
    expect(Stack).toBeTypeOf("function");
    expect(Switch).toBeTypeOf("function");
    expect(Text).toBeTypeOf("function");
    expect(Toggle).toBeTypeOf("function");
  });
});
