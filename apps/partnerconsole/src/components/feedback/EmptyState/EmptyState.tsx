import type { ReactNode } from "react";
import { Box } from "@/components/ui/Box";
import { Heading } from "@/components/ui/Heading";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { cn } from "@/utils/className";

export function EmptyState({
  title,
  body,
  icon,
  compact,
  className,
}: {
  title: string;
  body?: ReactNode;
  icon?: ReactNode;
  compact?: boolean;
  className?: string;
}) {
  return (
    <Stack
      align="center"
      className={cn(
        "rounded-lg border border-dashed border-line-2 bg-paper text-center",
        compact ? "px-5 py-8" : "px-6 py-10",
        className,
      )}
    >
      {icon ? (
        <Box className="mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
          {icon}
        </Box>
      ) : null}
      <Heading level={3} className={compact ? "text-[15px]" : "text-[17px]"}>
        {title}
      </Heading>
      {body ? <Text className="mt-1.5 max-w-[420px] text-[13.5px] text-muted">{body}</Text> : null}
    </Stack>
  );
}
