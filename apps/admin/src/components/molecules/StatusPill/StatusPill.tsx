import type { Tone } from "@/libs/types/tone";
import { cn } from "@/libs/utils/className";

const tones: Record<Tone, string> = {
  warn: "bg-amber-bg text-amber-ink",
  bad: "bg-rose-bg text-rose-ink",
  good: "bg-wash text-dark",
  info: "bg-blue-bg text-blue",
  quiet: "bg-gray-pill text-ink-2",
};

/** The label says the state. The tone only helps the eye, so never leave the label out. */
export function StatusPill({ tone, label }: { tone: Tone; label: string }) {
  return (
    <span
      data-tone={tone}
      className={cn(
        "inline-block rounded-full px-2.5 py-0.5 text-xs font-semibold whitespace-nowrap",
        tones[tone],
      )}
    >
      {label}
    </span>
  );
}
