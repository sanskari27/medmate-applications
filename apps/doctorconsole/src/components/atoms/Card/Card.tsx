import { Box, Heading, Text } from "@medmate/ui";

export function Card({ title, body }: { title: string; body: string }) {
  return (
    <Box className="min-w-0 flex-1 rounded-lg border border-line bg-paper p-4 shadow-card">
      <Heading level={3} className="text-[15px]">
        {title}
      </Heading>
      <Text className="mt-1 text-[13.5px] text-muted">{body}</Text>
    </Box>
  );
}
