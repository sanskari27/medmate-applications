import { cn } from "../cn";
import { Input, type InputProps } from "../Input";
import { amountShakeClass } from "./amountShakeClass";

export type AmountInputProps = InputProps & {
  shakeOnError?: boolean | number;
};

export function AmountInput({
  shakeOnError,
  className,
  inputMode = "decimal",
  "aria-invalid": ariaInvalid,
  ...props
}: AmountInputProps) {
  const shaking = Boolean(shakeOnError);
  return (
    <Input
      {...props}
      inputMode={inputMode}
      aria-invalid={ariaInvalid ?? (shaking ? true : undefined)}
      className={cn(className, amountShakeClass(shakeOnError))}
    />
  );
}
