import { Box, Heading, Stack, Text } from "@medmate/ui";
import { CashHeld } from "./components/CashHeld";
import { CashoutQueue } from "./components/CashoutQueue";

export function RiderCashPage() {
  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4">
        <Heading level={2}>Rider cash</Heading>
        <Text className="text-[13px] text-muted">
          Record the cash riders hand in and pay their cash-outs
        </Text>
      </Box>
      <Stack className="gap-6">
        <CashHeld />
        <CashoutQueue />
      </Stack>
    </Box>
  );
}
