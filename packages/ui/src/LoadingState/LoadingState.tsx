import { Text } from "../Text";

export function LoadingState({ label = "Loading…" }: { label?: string }) {
  return (
    <Text role="status" className="text-sm text-muted">
      {label}
    </Text>
  );
}
