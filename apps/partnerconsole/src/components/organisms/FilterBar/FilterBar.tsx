import { useState, type ReactNode } from "react";
import { Box, Button, FilterChip, FilterField, Input, Stack, Text } from "@medmate/ui";
import { IconSearch } from "@/components/atoms/Icon";

export type FilterChipItem = { key: string; label: string; onRemove: () => void };

const toolbar =
  "[&_[data-slot=label]]:sr-only [&_[data-slot=stack]]:gap-0 [&_[data-slot=input]]:h-9 [&_[data-slot=select]]:h-9 [&_[data-slot=input]]:rounded-lg [&_[data-slot=select]]:rounded-lg";

export function FilterBar({
  search,
  primary,
  extra,
  extraCount,
  chips,
  onClear,
  actions,
}: {
  search: ReactNode;
  primary?: ReactNode;
  extra?: ReactNode;
  extraCount: number;
  chips: FilterChipItem[];
  onClear?: () => void;
  actions?: ReactNode;
}) {
  const [open, setOpen] = useState(false);
  return (
    <Stack className="mb-4 gap-2">
      <Stack direction="row" align="center" wrap className={`gap-2 ${toolbar}`}>
        <Box className="relative min-w-[220px] max-w-sm flex-[1_1_220px] [&_input]:pl-9">
          <Box className="pointer-events-none absolute top-1/2 left-3 z-[1] -translate-y-1/2 text-faint">
            <IconSearch size={16} />
          </Box>
          {search}
        </Box>
        {primary}
        {extra ? (
          <Button
            type="button"
            size="sm"
            variant={open || extraCount > 0 ? "secondary" : "ghost"}
            aria-expanded={open}
            aria-label="More filters"
            className="h-9 rounded-lg px-3"
            onClick={() => setOpen((current) => !current)}
          >
            Filters
            {extraCount > 0 ? (
              <Text
                as="span"
                aria-hidden
                className="rounded-full bg-mid/15 px-1.5 text-[11px] font-bold text-mid"
              >
                {extraCount}
              </Text>
            ) : null}
          </Button>
        ) : null}
        <Box className="flex-1" />
        {actions}
      </Stack>
      {open && extra ? (
        <Box className="grid gap-4 rounded-xl bg-wash-2 px-4 py-4 sm:grid-cols-2 lg:grid-cols-3">
          {extra}
        </Box>
      ) : null}
      {chips.length > 0 ? (
        <Stack direction="row" wrap align="center" className="gap-1.5">
          {chips.map((chip) => (
            <FilterChip key={chip.key} pressed onClick={chip.onRemove} className="pr-2">
              {chip.label}
              <Text as="span" aria-hidden className="text-[11px] leading-none opacity-60">
                ×
              </Text>
              <Text as="span" className="sr-only">
                Remove
              </Text>
            </FilterChip>
          ))}
          {onClear ? (
            <Button type="button" variant="link" className="text-xs" onClick={onClear}>
              Clear all
            </Button>
          ) : null}
        </Stack>
      ) : null}
    </Stack>
  );
}

export function FilterRange({
  label,
  min,
  max,
  minLabel,
  maxLabel,
  onMin,
  onMax,
}: {
  label: string;
  min: string;
  max: string;
  minLabel: string;
  maxLabel: string;
  onMin: (value: string) => void;
  onMax: (value: string) => void;
}) {
  return (
    <FilterField label={label}>
      <Box className="flex items-center gap-2 rounded-lg border border-line-2 bg-paper px-2">
        <Input
          aria-label={minLabel}
          inputMode="decimal"
          placeholder="Min"
          variant="plain"
          className="min-w-0 py-2"
          value={min}
          onChange={(event) => onMin(event.target.value)}
        />
        <Text as="span" className="text-13 text-faint">
          –
        </Text>
        <Input
          aria-label={maxLabel}
          inputMode="decimal"
          placeholder="Max"
          variant="plain"
          className="min-w-0 py-2"
          value={max}
          onChange={(event) => onMax(event.target.value)}
        />
      </Box>
    </FilterField>
  );
}

export function FilterChoice({
  label,
  options,
  selected,
  onToggle,
}: {
  label: string;
  options: { value: string; label: string }[];
  selected: string[];
  onToggle: (value: string) => void;
}) {
  return (
    <FilterField label={label}>
      <Box className="flex flex-wrap gap-1 rounded-lg bg-wash-2 p-1">
        {options.map((option) => (
          <FilterChip
            key={option.value}
            pressed={selected.includes(option.value)}
            className={selected.includes(option.value) ? undefined : "bg-transparent"}
            onClick={() => onToggle(option.value)}
          >
            {option.label}
          </FilterChip>
        ))}
      </Box>
    </FilterField>
  );
}
