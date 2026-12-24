import type { ReactNode } from "react";
import { IconAlert, IconCheck, IconInfo } from "@/components/atoms/Icon";
import type { Tone } from "@/libs/types/tone";
import { cn } from "@/libs/utils/className";

type NoticeTone = Exclude<Tone, "quiet">;

const tones: Record<NoticeTone, { box: string; icon: ReactNode }> = {
  good: { box: "border-[#b7dcc6] bg-wash text-dark", icon: <IconCheck size={18} /> },
  warn: { box: "border-[#f0d3a0] bg-amber-bg text-amber-ink", icon: <IconAlert size={18} /> },
  bad: { box: "border-[#f5c2c2] bg-rose-bg text-rose-ink", icon: <IconAlert size={18} /> },
  info: { box: "border-[#c5d8fb] bg-blue-bg text-ink", icon: <IconInfo size={18} /> },
};

/** A line above the content: a warning about the record, or the result of an action. */
export function Notice({
  tone,
  action,
  children,
}: {
  tone: NoticeTone;
  action?: ReactNode;
  children: ReactNode;
}) {
  return (
    <div
      className={cn(
        "flex items-start gap-2.5 rounded-sm border px-3.5 py-2.5 text-[13.5px]",
        tones[tone].box,
      )}
    >
      <span className="mt-px shrink-0">{tones[tone].icon}</span>
      {/* Bad news is read out at once, without the button beside it, because a change of its text
          would repeat the news. A good result stands in the status region of the `Page`. */}
      <div role={tone === "bad" ? "alert" : undefined} className="min-w-0 flex-1">
        {children}
      </div>
      {action}
    </div>
  );
}
