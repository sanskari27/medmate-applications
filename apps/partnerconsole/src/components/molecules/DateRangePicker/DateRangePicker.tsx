import { useEffect, useLayoutEffect, useRef, useState, type ChangeEvent } from "react";
import { createPortal } from "react-dom";
import { Box, Input, Text } from "@medmate/ui";
import { IconCalendar } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";

export type DateRangeChoice = {
  key: string;
  label: string;
  from?: string;
  to?: string;
};

export function matchDateRange(
  from: string,
  to: string,
  choices: DateRangeChoice[],
  fallback = "custom",
) {
  if (!from && !to) {
    const open = choices.find((item) => item.key === "all");
    if (open) return open.key;
  }
  const hit = choices.find(
    (item) => item.key !== "custom" && item.from === from && item.to === to && from && to,
  );
  return hit?.key ?? fallback;
}

export function formatRangeDay(iso: string) {
  const [year, month, day] = iso.split("-").map(Number);
  if (!year || !month || !day) return iso;
  return new Date(Date.UTC(year, month - 1, day)).toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    timeZone: "UTC",
  });
}

export function placeMenu(
  trigger: { left: number; right: number; top: number; bottom: number },
  menu: { width: number; height: number },
  view: { width: number; height: number },
) {
  const gap = 6;
  const pad = 8;
  let left = trigger.left;
  if (left + menu.width > view.width - pad) left = trigger.right - menu.width;
  left = Math.max(pad, Math.min(left, view.width - menu.width - pad));
  const below = view.height - trigger.bottom - gap - pad;
  const above = trigger.top - gap - pad;
  const openUp = below < menu.height && above > below;
  const maxHeight = Math.max(120, openUp ? above : below);
  const height = Math.min(menu.height, maxHeight);
  let top = openUp ? trigger.top - gap - height : trigger.bottom + gap;
  top = Math.max(pad, Math.min(top, view.height - pad - height));
  return { left, top, maxHeight };
}

function choiceCaption(choice: DateRangeChoice) {
  if (choice.key === "custom") return "Pick dates";
  if (choice.key === "all") return "All dates";
  if (choice.from && choice.to) {
    if (choice.from === choice.to) return formatRangeDay(choice.from);
    return `${formatRangeDay(choice.from)} – ${formatRangeDay(choice.to)}`;
  }
  return choice.from || choice.to || "";
}

export function DateRangePicker({
  label = "Date range",
  value,
  from,
  to,
  choices,
  onChoice,
  onFrom,
  onTo,
}: {
  label?: string;
  value: string;
  from: string;
  to: string;
  choices: DateRangeChoice[];
  onChoice: (key: string) => void;
  onFrom: (value: string) => void;
  onTo: (value: string) => void;
}) {
  const root = useRef<HTMLDivElement>(null);
  const menu = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState(false);
  const [box, setBox] = useState({ left: 8, top: 8, maxHeight: 360 });
  const selected = choices.find((item) => item.key === value);
  const trigger =
    value === "custom" && from && to
      ? `${formatRangeDay(from)} – ${formatRangeDay(to)}`
      : (selected?.label ?? "Custom");

  useLayoutEffect(() => {
    if (!open) return;
    function place() {
      const rect = root.current!.getBoundingClientRect();
      const width = Math.min(340, window.innerWidth - 16);
      const inner = menu.current!.firstElementChild as HTMLElement;
      // scrollHeight is the full list even after maxHeight clips the visible box
      const height = inner.scrollHeight + menu.current!.offsetHeight - inner.clientHeight || 360;
      setBox(
        placeMenu(
          rect,
          { width, height },
          { width: window.innerWidth, height: window.innerHeight },
        ),
      );
    }
    place();
    window.addEventListener("resize", place);
    window.addEventListener("scroll", place, true);
    return () => {
      window.removeEventListener("resize", place);
      window.removeEventListener("scroll", place, true);
    };
  }, [open, value]);

  useEffect(() => {
    if (!open) return;
    function onPointer(event: MouseEvent) {
      const target = event.target as Node;
      if (root.current?.contains(target) || menu.current?.contains(target)) return;
      setOpen(false);
    }
    function onKey(event: KeyboardEvent) {
      if (event.key === "Escape") setOpen(false);
    }
    document.addEventListener("mousedown", onPointer);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onPointer);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  return (
    <Box ref={root} className="relative">
      <button
        type="button"
        aria-label={label}
        aria-expanded={open}
        aria-haspopup="true"
        className={cn(
          "inline-flex h-9 items-center gap-2 rounded-lg border border-line-2 bg-paper px-3 text-13 font-bold text-ink-2 hover:bg-wash-2",
          open && "border-mid bg-wash-2",
        )}
        onClick={() => setOpen((current) => !current)}
      >
        <IconCalendar size={15} />
        {trigger}
      </button>
      {open
        ? createPortal(
            <Box
              ref={menu}
              aria-label={`${label} choices`}
              className="fixed z-[90] w-[min(100vw-1rem,340px)] overflow-hidden rounded-xl border border-line bg-paper shadow-pop"
              style={{ left: box.left, top: box.top }}
            >
              <Box className="overflow-y-auto p-1" style={{ maxHeight: box.maxHeight }}>
                {choices.map((choice) => {
                  const active = choice.key === value;
                  return (
                    <button
                      key={choice.key}
                      type="button"
                      aria-label={choice.label}
                      aria-pressed={active}
                      className={cn(
                        "flex w-full items-center justify-between gap-3 rounded-lg px-2.5 py-1.5 text-left text-13 hover:bg-wash-2",
                        active && "bg-wash font-bold text-mid",
                      )}
                      onClick={() => {
                        onChoice(choice.key);
                        if (choice.key !== "custom") setOpen(false);
                      }}
                    >
                      <span>{choice.label}</span>
                      <Text as="span" className="text-xs font-medium text-muted">
                        {choiceCaption(choice)}
                      </Text>
                    </button>
                  );
                })}
                {value === "custom" ? (
                  <Box className="mt-1 flex items-center gap-2 border-t border-line px-1.5 py-2">
                    <Input
                      aria-label="From"
                      type="date"
                      value={from}
                      onChange={(event: ChangeEvent<HTMLInputElement>) =>
                        onFrom(event.target.value)
                      }
                      className="h-9 min-w-0 flex-1 rounded-lg"
                    />
                    <Text as="span" className="text-muted">
                      →
                    </Text>
                    <Input
                      aria-label="To"
                      type="date"
                      value={to}
                      onChange={(event: ChangeEvent<HTMLInputElement>) => onTo(event.target.value)}
                      className="h-9 min-w-0 flex-1 rounded-lg"
                    />
                  </Box>
                ) : null}
              </Box>
            </Box>,
            document.body,
          )
        : null}
    </Box>
  );
}
