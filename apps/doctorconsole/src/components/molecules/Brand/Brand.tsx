import { Stack, Text } from "@medmate/ui";
import { Mark } from "@/components/atoms/Mark";

export function Brand({ compact = false }: { compact?: boolean }) {
  return (
    <Stack
      direction="row"
      align="center"
      justify={compact ? "center" : "start"}
      gap={3}
      className="relative z-[1]"
    >
      <Mark />
      <Stack gap={0}>
        <Text
          as="span"
          className={
            compact
              ? "block font-display text-[17px] font-extrabold text-dark"
              : "block font-display text-[17px] font-extrabold text-white"
          }
        >
          <Text as="span" className="text-[1em] leading-[inherit] text-gold not-italic">
            Namma
          </Text>{" "}
          MedMate
        </Text>
        <Text
          as="span"
          className={
            compact
              ? "text-[9px] font-bold tracking-[0.16em] text-mid uppercase"
              : "text-[9px] font-bold tracking-[0.16em] text-mint uppercase"
          }
        >
          Clinic console
        </Text>
      </Stack>
    </Stack>
  );
}
