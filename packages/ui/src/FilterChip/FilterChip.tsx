import type { ButtonHTMLAttributes, ReactNode } from "react";
import { Button } from "../Button";
import { cn } from "../cn";

export function FilterChip({
  pressed,
  children,
  className,
  ...props
}: {
  pressed?: boolean;
  children: ReactNode;
} & ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <Button
      type="button"
      variant="ghost"
      size="sm"
      aria-pressed={pressed}
      className={cn(
        "h-7 rounded-full border-0 px-2.5 text-xs font-medium shadow-none",
        pressed
          ? "bg-wash text-mid hover:bg-wash hover:text-mid"
          : "bg-wash-2 text-ink-2 hover:bg-line hover:text-ink-2",
        className,
      )}
      {...props}
    >
      {children}
    </Button>
  );
}
