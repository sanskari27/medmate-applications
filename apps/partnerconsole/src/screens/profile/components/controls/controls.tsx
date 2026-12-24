import type { ReactNode } from "react";
import { Box, Heading, Stack, Text, Toggle } from "@medmate/ui";

import { cn } from "@/libs/utils/className";
import { cardClass } from "../formStyles";

export function ProfileSection({
  id,
  title,
  hint,
  action,
  children,
}: {
  id: string;
  title: string;
  hint?: string;
  action?: ReactNode;
  children: ReactNode;
}) {
  return (
    <section id={id} tabIndex={-1} aria-labelledby={`${id}-title`} className={cardClass}>
      <Stack direction="row" align="start" justify="between" wrap className="gap-x-4 gap-y-2">
        <Stack className="min-w-0 gap-1">
          <Heading
            id={`${id}-title`}
            level={2}
            className="text-base font-bold tracking-tight text-ink"
          >
            {title}
          </Heading>
          {hint ? <Text variant="muted">{hint}</Text> : null}
        </Stack>
        {action}
      </Stack>
      {children}
    </section>
  );
}

export function ProfileSelect({
  id,
  value,
  options,
  disabled = false,
  onChange,
}: {
  id: string;
  value: string;
  options: readonly { value: string; label: string }[];
  disabled?: boolean;
  onChange: (value: string) => void;
}) {
  return (
    <Box className="relative">
      <select
        id={id}
        value={value}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value)}
        className={cn(
          "w-full appearance-none rounded-sm border border-line-2 px-3 py-[9px] pr-9 text-sm outline-none focus:border-mid focus:shadow-focus max-[767px]:text-base",
          disabled ? "cursor-not-allowed bg-wash-2 text-muted" : "bg-paper text-ink",
        )}
      >
        {options.map((option) => (
          <option key={option.value || "empty"} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
      <Box className="pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-muted">
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden>
          <path
            d="m6 9 6 6 6-6"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      </Box>
    </Box>
  );
}

export function ToggleRow({
  label,
  on,
  badge,
  onToggle,
}: {
  label: string;
  on: boolean;
  badge?: string;
  onToggle: () => void;
}) {
  return (
    <Stack direction="row" align="center" className="gap-3">
      <Text as="span" className="min-w-0 flex-1 text-sm font-bold text-ink">
        {label}
        {badge ? (
          <Text
            as="span"
            className="ml-2 rounded-full bg-wash px-1.5 py-0.5 text-xs font-bold text-mid"
          >
            {badge}
          </Text>
        ) : null}
      </Text>
      <Toggle checked={on} aria-label={label} onChange={() => onToggle()} />
    </Stack>
  );
}
