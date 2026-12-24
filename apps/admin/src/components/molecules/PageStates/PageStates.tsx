import { useEffect, useRef, type ReactNode } from "react";
import { Button, Heading, Text } from "@medmate/ui";
import { argKey, type AsyncState } from "@/libs/types/asyncState";
import { useOnline } from "@/libs/hooks/useOnline";
import { problemMessage } from "@/libs/utils/problemMessage";
import { Notice } from "../Notice";

/** The label names what loads, for example "Loading orders". */
export function LoadingState({ label }: { label: string }) {
  return (
    <div role="status" className="grid gap-3 px-4 py-5">
      <Text className="text-[13.5px] text-muted">{label}</Text>
      {["w-full", "w-11/12", "w-4/5", "w-2/3"].map((width) => (
        <div
          key={width}
          aria-hidden
          className={`h-3.5 rounded-xs bg-line/80 motion-safe:animate-pulse ${width}`}
        />
      ))}
    </div>
  );
}

export function TryAgain({ onRetry, busy }: { onRetry: () => void; busy: boolean }) {
  return (
    // Never `disabled`: that would take the focus away from the person who pressed it.
    <Button
      type="button"
      size="sm"
      variant="line"
      aria-disabled={busy}
      onClick={busy ? undefined : onRetry}
    >
      {busy ? "Trying again" : "Try again"}
    </Button>
  );
}

export function ErrorState({
  message,
  onRetry,
  busy = false,
}: {
  message: string;
  onRetry: () => void;
  /** Another try is running. The error stays until its answer. */
  busy?: boolean;
}) {
  const online = useOnline();
  return (
    <div className="grid justify-items-center gap-1.5 px-6 py-14 text-center">
      {/* The button stands outside: its text changes on each refresh, and an alert repeats itself. */}
      <div role="alert" className="grid justify-items-center gap-1.5">
        <Heading level={2} className="text-base">
          {online ? message : "You are offline"}
        </Heading>
        <Text className="mb-3 max-w-[60ch] text-[13.5px] text-muted">
          {online
            ? "Nothing was changed. If it fails again, tell the person who runs the portal."
            : "This page loads by itself when the connection is back."}
        </Text>
      </div>
      <TryAgain onRetry={onRetry} busy={busy} />
    </div>
  );
}

/**
 * Shows the loading, error and loaded state of one request.
 * Data that was asked with another `arg` belongs to another record, so it is not shown.
 * With `keep`, a list keeps its old rows, dimmed, until the rows of the new filter arrive.
 * It loads again by itself when the connection is back.
 */
export function Loaded<T>({
  state,
  arg,
  keep = false,
  loading,
  failed,
  onRetry,
  frame = (part) => part,
  children,
}: {
  state: AsyncState<T>;
  arg?: unknown;
  keep?: boolean;
  loading: string;
  failed: string;
  onRetry: () => void;
  /** What stands around the loading and the error state. See `LoadedRecord`. */
  frame?: (part: ReactNode) => ReactNode;
  children: (data: T) => ReactNode;
}) {
  const online = useOnline();
  const wasOffline = useRef(!online);
  const retry = useRef(onRetry);
  retry.current = onRetry;
  useEffect(() => {
    if (online && wasOffline.current) retry.current();
    wasOffline.current = !online;
  }, [online]);

  const mine = state.key === argKey(arg);
  const busy = state.status === "loading";
  // While a failed request runs again, its error stays. See `markPending`.
  const down = state.status === "failed" || state.error !== null;
  const message = problemMessage(state.error, failed);
  if (state.data == null || (!mine && (down || !keep))) {
    return frame(
      down ? (
        <ErrorState message={message} onRetry={onRetry} busy={busy} />
      ) : (
        <LoadingState label={loading} />
      ),
    );
  }
  return (
    <div aria-busy={!mine} className={mine ? undefined : "opacity-55 transition-opacity"}>
      {!online ? (
        <div className="p-3">
          <Notice tone="warn">
            You are offline. What you see is from before. It loads again when the connection is
            back.
          </Notice>
        </div>
      ) : down ? (
        <div className="p-3">
          <Notice tone="bad" action={<TryAgain onRetry={onRetry} busy={busy} />}>
            {message}. What you see is from before.
          </Notice>
        </div>
      ) : null}
      {children(state.data)}
    </div>
  );
}
