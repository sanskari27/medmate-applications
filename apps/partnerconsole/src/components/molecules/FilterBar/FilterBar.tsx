import type { ChangeEvent, ReactNode, SelectHTMLAttributes } from "react";
import { Box, Input, Select } from "@medmate/ui";
import { IconSearch } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";

export function FilterBar({
  label = "Filters",
  children,
  className,
}: {
  label?: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <Box
      role="search"
      aria-label={label}
      className={cn(
        "mb-4 flex flex-wrap items-center gap-2 rounded-xl border border-line bg-paper p-2 shadow-sm",
        className,
      )}
    >
      {children}
    </Box>
  );
}

export function SearchField({
  label,
  placeholder,
  value,
  onChange,
  className,
}: {
  label: string;
  placeholder?: string;
  value: string;
  onChange: (value: string) => void;
  className?: string;
}) {
  return (
    <Box
      className={cn(
        "flex h-9 min-w-[220px] flex-1 items-center gap-2 rounded-lg bg-wash-2 px-3",
        className,
      )}
    >
      <Box className="shrink-0 text-mid">
        <IconSearch size={16} />
      </Box>
      <Input
        variant="plain"
        aria-label={label}
        placeholder={placeholder}
        value={value}
        onChange={(event: ChangeEvent<HTMLInputElement>) => onChange(event.target.value)}
      />
    </Box>
  );
}

export function FilterSelect({ className, ...props }: SelectHTMLAttributes<HTMLSelectElement>) {
  return <Select className={cn("h-9 min-w-[132px] rounded-lg text-13", className)} {...props} />;
}
