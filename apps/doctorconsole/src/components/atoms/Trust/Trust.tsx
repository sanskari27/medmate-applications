import { Box, Stack, Text } from "@medmate/ui";

export function Trust({ label }: { label: string }) {
  return (
    <Stack direction="row" align="center" className="gap-2.5">
      <Box className="grid h-7 w-7 place-items-center rounded-sm bg-white/12 text-mint">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden>
          <path
            d="M20 6 9 17l-5-5"
            stroke="currentColor"
            strokeWidth="2.2"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      </Box>
      <Text as="span" className="text-[13.5px] font-semibold text-white/92">
        {label}
      </Text>
    </Stack>
  );
}
