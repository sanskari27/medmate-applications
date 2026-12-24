import { useEffect, useState } from "react";
import { Button } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { useAction } from "@/libs/hooks/useAction";
import type { Right } from "@/libs/types";
import { useCan } from "@/store/slices/auth";

const HIDE_AFTER = 60_000;

/**
 * A bank or identity number. Everybody sees the masked text. A role with the right can press
 * "Show" and give a reason: only then is the full value fetched, and the server writes who saw it.
 * It hides again after 60 seconds.
 */
export function MaskedValue({
  name,
  masked,
  right,
  reveal,
}: {
  /** Completes "Show …", for example "account number". */
  name: string;
  /** For example "•••• 7890" or "ra•••@okaxis", see `maskText`. Empty when nothing is stored. */
  masked: string | null | undefined;
  right: Right;
  /** Fetches the full value. The reason is kept with the name of the person. */
  reveal: (reason: string) => Promise<string>;
}) {
  const can = useCan();
  const [shown, setShown] = useState<{ full: string; masked: typeof masked } | null>(null);
  // The record can load again with another number, and the old one must not stand in its place.
  const full = shown && shown.masked === masked ? shown.full : null;
  const [asking, setAsking] = useState(false);
  const { busy, error, run, clear } = useAction("Could not show this number");
  useEffect(() => {
    if (!shown) return;
    const timer = window.setTimeout(() => setShown(null), HIDE_AFTER);
    return () => window.clearTimeout(timer);
  }, [shown]);

  async function show(reason: string) {
    if (await run(async () => setShown({ full: await reveal(reason), masked }))) setAsking(false);
  }

  if (!masked) return "—";
  const [start, end] = masked.split(/•+/).map((part) => part.trim());
  const spoken = [
    start && `Starts with ${start}`,
    end && `${start ? "ends" : "Ends"} in ${end}`,
  ].filter(Boolean);
  return (
    <span className="inline-flex flex-wrap items-baseline gap-x-2 tabular-nums">
      {full ?? (
        <span>
          <span aria-hidden>{masked}</span>
          <span className="sr-only">{spoken.join(", ") || "Hidden"}</span>
        </span>
      )}
      {can(right) ? (
        <Button
          type="button"
          variant="link"
          size="sm"
          aria-label={`${full === null ? "Show" : "Hide"} ${name}`}
          onClick={() => {
            clear();
            if (full === null) setAsking(true);
            else setShown(null);
          }}
        >
          {full === null ? "Show" : "Hide"}
        </Button>
      ) : null}
      {asking ? (
        <ActionDialog
          title={`Show ${name}?`}
          confirm="Show number"
          reason={{ limit: 500 }}
          busy={busy}
          error={error}
          onClose={() => setAsking(false)}
          onConfirm={(reason) => void show(reason)}
        >
          <p className="m-0">
            The full number shows for one minute. Your name, the time and your reason are stored.
          </p>
        </ActionDialog>
      ) : null}
    </span>
  );
}
