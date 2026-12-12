import { Box, Text } from "@medmate/ui";
import { Toggle } from "@/components/ui/Toggle";

export function ToggleRow({
  label,
  on,
  disabled = false,
  onClick,
}: {
  label: string;
  on: boolean;
  disabled?: boolean;
  onClick: () => void;
}) {
  return (
    <Box className="flex items-center justify-between border-b border-line px-0 py-[9px]">
      <Text as="span" className="text-[13px] font-semibold">
        {label}
      </Text>
      <Toggle checked={on} disabled={disabled} aria-label={label} onChange={() => onClick()} />
    </Box>
  );
}
