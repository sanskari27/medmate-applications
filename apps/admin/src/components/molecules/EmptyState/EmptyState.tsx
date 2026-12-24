import type { ReactNode } from "react";
import { Heading, Text } from "@medmate/ui";

/** Says why nothing is here, and what fills it or what to do. */
export function EmptyState({
  title,
  body,
  action,
}: {
  title: string;
  body: ReactNode;
  action?: ReactNode;
}) {
  return (
    <div className="grid justify-items-center gap-1.5 px-6 py-14 text-center">
      <Heading level={2} className="text-base">
        {title}
      </Heading>
      <Text className="max-w-[60ch] text-[13.5px] text-muted" asChild>
        <div>{body}</div>
      </Text>
      {action ? <div className="mt-3">{action}</div> : null}
    </div>
  );
}
