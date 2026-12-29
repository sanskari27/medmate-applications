import type { ComponentProps } from "react";
import { cn } from "@/libs/utils/className";

/** The label is also the tooltip, because the button shows only an icon. */
export function IconButton({
  label,
  className,
  ...props
}: ComponentProps<"button"> & { label: string }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      className={cn(
        "grid size-9 shrink-0 cursor-pointer place-items-center rounded-sm text-ink-2 transition-colors duration-150 hover:bg-wash hover:text-mid disabled:pointer-events-none disabled:text-faint/60",
        className,
      )}
      {...props}
    />
  );
}
