import type { ComponentProps } from "react";
import { amountShakeClass } from "../AmountInput";
import { cn } from "../cn";

export function Select({
  className,
  shakeOnError,
  ...props
}: ComponentProps<"select"> & { shakeOnError?: boolean | number }) {
  return (
    <select
      data-slot="select"
      className={cn(
        "h-10 rounded-sm border border-line-2 bg-paper px-3 text-[13.5px] text-ink outline-none focus:border-mid focus:shadow-focus",
        amountShakeClass(shakeOnError),
        className,
      )}
      {...props}
    />
  );
}
