import type { ButtonHTMLAttributes, ReactNode } from "react";
import { Button } from "@/components/ui/Button";
import { cn } from "@/utils/className";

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
      aria-pressed={pressed}
      className={cn(
        "h-8 rounded-full border px-3 text-[12.5px] font-semibold shadow-none",
        pressed
          ? "border-dark bg-dark text-white hover:border-dark hover:bg-dark hover:text-white"
          : "border-line-2 bg-paper text-ink-2 hover:border-line-2 hover:bg-wash",
        className,
      )}
      {...props}
    >
      {children}
    </Button>
  );
}
