import { Button, Heading, Stack, Text } from "@medmate/ui";

export function AccountRestricted() {
  return (
    <Stack className="gap-4">
      <Stack className="gap-1">
        <Heading level={2}>Your account is restricted.</Heading>
        <Text className="text-[13px] text-muted">Contact us to get it unblocked.</Text>
      </Stack>
      <Button asChild>
        <a href="mailto:support@nammamedmate.com">Contact us</a>
      </Button>
    </Stack>
  );
}
