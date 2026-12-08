import { Text } from "@/components/ui/Text";

export function LoadingState({ label = "Loading…" }: { label?: string }) {
  return (
    <Text role="status" className="text-[13.5px] text-muted">
      {label}
    </Text>
  );
}
