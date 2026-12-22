import type { ReactNode } from "react";
import { Box, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";

export type PillTone = "green" | "gray" | "amber" | "rose" | "blue" | "teal";

const toneClass: Record<PillTone, string> = {
  green: "bg-wash text-mid",
  gray: "bg-gray-pill text-muted",
  amber: "bg-amber-bg text-gold-d",
  rose: "bg-rose-bg text-rose",
  blue: "bg-blue-bg text-blue",
  teal: "bg-teal-bg text-teal",
};

const HASH_TONES: PillTone[] = ["green", "blue", "teal", "amber", "gray"];

export function hashTone(value: string): PillTone {
  let hash = 0;
  for (const char of value) hash = (hash + char.charCodeAt(0)) % HASH_TONES.length;
  return HASH_TONES[hash] as PillTone;
}

export function expiryPillTone(tone: "rose" | "gold" | "gray"): PillTone {
  if (tone === "rose") return "rose";
  if (tone === "gold") return "amber";
  return "gray";
}

export function TonePill({
  tone = "gray",
  dot = false,
  children,
  className,
  title,
}: {
  tone?: PillTone;
  dot?: boolean;
  children: ReactNode;
  className?: string;
  title?: string;
}) {
  return (
    <Text
      as="span"
      title={title}
      className={cn(
        "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-xs font-bold whitespace-nowrap",
        toneClass[tone],
        className,
      )}
    >
      {dot ? <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" /> : null}
      {children}
    </Text>
  );
}

export function NameCell({ title, subtitle }: { title: ReactNode; subtitle?: ReactNode }) {
  return (
    <Box>
      <Text className="text-13 font-bold break-words whitespace-normal text-ink">{title}</Text>
      {subtitle ? <Text className="text-xs leading-normal text-muted">{subtitle}</Text> : null}
    </Box>
  );
}
