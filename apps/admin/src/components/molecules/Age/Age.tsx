import { ageText, displayDateTime } from "@/libs/utils/dateUtils";

/** How long an item waits. The exact time in India is in the tooltip. */
export function Age({ since }: { since: string | null }) {
  if (!since) return "—";
  return (
    <time
      dateTime={since}
      title={displayDateTime(since)}
      className="whitespace-nowrap tabular-nums"
    >
      {ageText(since)}
    </time>
  );
}
