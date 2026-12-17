import type { ComponentProps } from "react";
import { cn } from "../cn";
import { Input, type InputProps } from "../Input";
import { Text } from "../Text";
import { phoneDigits } from "./phoneDigits";

export function PhoneInput({
  className,
  value,
  onChange,
  controlSize,
  disabled,
  autoComplete = "tel",
  ...props
}: Omit<
  ComponentProps<"input">,
  "value" | "onChange" | "type" | "inputMode" | "maxLength" | "size" | "placeholder"
> & {
  value: string;
  onChange: (digits: string) => void;
  controlSize?: InputProps["controlSize"];
}) {
  return (
    <div
      className={cn(
        "flex w-full items-stretch overflow-hidden rounded-sm border border-line bg-paper outline-none",
        disabled && "bg-[#e9efeb]",
      )}
      data-slot="phone-input"
    >
      <Text
        as="span"
        aria-hidden="true"
        className={cn(
          "grid shrink-0 place-items-center border-r border-line-2 bg-wash px-3.5 font-extrabold text-dark",
          controlSize === "sm" && "px-2.5 text-xs",
          disabled && "text-faint",
        )}
      >
        +91
      </Text>
      <Input
        autoComplete={autoComplete}
        {...props}
        variant="plain"
        placeholder="98XXXXXXXX"
        className={cn("min-w-0 flex-1 px-3", className)}
        controlSize={controlSize}
        disabled={disabled}
        inputMode="numeric"
        maxLength={10}
        pattern="[0-9]{10}"
        value={phoneDigits(value)}
        onChange={(event) => onChange(phoneDigits(event.target.value))}
      />
    </div>
  );
}
