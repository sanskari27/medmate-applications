import type { ReactNode } from "react";
import { Box, CardLine, FitText } from "@medmate/ui";
import { cn } from "@/libs/utils/className";

export type StatStripItem = {
  key?: string;
  label: string;
  value: string;
  hint?: string;
  onClick?: () => void;
  valueClass?: string;
  extra?: ReactNode;
};

export function StatStrip({ items, className }: { items: StatStripItem[]; className?: string }) {
  if (items.length === 0) return null;
  return (
    <Box
      className={cn(
        "mb-4 overflow-hidden rounded-xl border border-line bg-paper shadow-sm",
        className,
      )}
    >
      <Box className="grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,148px),1fr))]">
        {items.map((item) => {
          const body = (
            <>
              <CardLine className="text-[11px] font-bold tracking-[0.06em] text-muted uppercase">
                {item.label}
              </CardLine>
              <FitText
                className={cn(
                  "mt-0.5 text-xl font-extrabold tabular-nums",
                  item.valueClass ?? "text-dark",
                )}
              >
                {item.value}
              </FitText>
              {item.hint ? <CardLine className="text-xs text-muted">{item.hint}</CardLine> : null}
              {item.extra}
            </>
          );
          const cell =
            "min-w-0 border-line px-4 py-3 max-[767px]:border-b sm:border-r sm:last:border-r-0";
          if (item.onClick) {
            return (
              <button
                key={item.key ?? item.label}
                type="button"
                onClick={item.onClick}
                className={cn(cell, "cursor-pointer bg-transparent text-left hover:bg-wash-2")}
              >
                {body}
              </button>
            );
          }
          return (
            <Box key={item.key ?? item.label} className={cell}>
              {body}
            </Box>
          );
        })}
      </Box>
    </Box>
  );
}
