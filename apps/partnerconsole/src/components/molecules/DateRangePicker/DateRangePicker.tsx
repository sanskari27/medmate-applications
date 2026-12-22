import { useEffect, useId, useRef, useState } from "react";
import { Box, Button, Input, Text } from "@medmate/ui";
import { IconCalendar } from "@/components/atoms/Icon";
import { DATE_PRESETS, dateRange, spanHint, type DatePreset } from "@/libs/utils/dateRange";

export function DateRangePicker({
  preset,
  from,
  to,
  today,
  onChange,
}: {
  preset: DatePreset;
  from: string;
  to: string;
  today: string;
  onChange: (next: { preset: DatePreset; from: string; to: string }) => void;
}) {
  const [open, setOpen] = useState(false);
  const [customDraft, setCustomDraft] = useState(preset === "custom");
  const root = useRef<HTMLDivElement>(null);
  const id = useId();
  const custom = preset === "custom" || customDraft;
  const label = custom ? spanHint(from, to) : dateRange(preset, today).label;

  useEffect(() => {
    if (!open) return;
    function close(event: MouseEvent) {
      if (!root.current?.contains(event.target as Node)) setOpen(false);
    }
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, [open]);

  return (
    <Box ref={root} className="relative">
      <Button
        type="button"
        variant="ghost"
        aria-label="Date range"
        aria-expanded={open}
        aria-haspopup="listbox"
        className="h-9 rounded-lg px-3 font-medium"
        onClick={() => setOpen((current) => !current)}
      >
        <IconCalendar size={15} />
        {label}
      </Button>
      {open ? (
        <Box
          role="listbox"
          aria-label="Date presets"
          className="absolute top-[calc(100%+6px)] left-0 z-40 max-h-[360px] min-w-[320px] overflow-y-auto rounded-xl border border-line bg-paper p-1.5 shadow-pop"
        >
          {DATE_PRESETS.map((item) => {
            const span = item.key === "custom" ? { from, to } : dateRange(item.key, today);
            const selected = preset === item.key;
            return (
              <Button
                key={item.key}
                type="button"
                variant="ghost"
                role="option"
                aria-selected={selected}
                className={`h-auto w-full justify-between rounded-lg px-3 py-2 font-medium ${
                  selected ? "bg-wash text-mid hover:bg-wash hover:text-mid" : ""
                }`}
                onClick={() => {
                  if (item.key === "custom") {
                    setCustomDraft(true);
                    onChange({ preset: "custom", from, to });
                    return;
                  }
                  setCustomDraft(false);
                  onChange({ preset: item.key, from: span.from, to: span.to });
                  setOpen(false);
                }}
              >
                <Text as="span" className="text-13">
                  {item.label}
                </Text>
                {item.key === "custom" ? null : (
                  <Text as="span" className="text-xs font-normal text-muted">
                    {spanHint(span.from, span.to)}
                  </Text>
                )}
              </Button>
            );
          })}
          {custom ? (
            <Box className="mt-1 flex items-center gap-2 rounded-lg bg-wash-2 px-2 py-2">
              <Input
                id={`${id}-from`}
                aria-label="From"
                type="date"
                value={from}
                onChange={(event) => onChange({ preset: "custom", from: event.target.value, to })}
                className="h-8"
              />
              <Text as="span" className="text-13 text-faint">
                –
              </Text>
              <Input
                id={`${id}-to`}
                aria-label="To"
                type="date"
                value={to}
                onChange={(event) => onChange({ preset: "custom", from, to: event.target.value })}
                className="h-8"
              />
            </Box>
          ) : null}
        </Box>
      ) : null}
    </Box>
  );
}
