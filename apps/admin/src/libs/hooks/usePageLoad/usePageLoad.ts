import { useState } from "react";
import { useLoad } from "@/libs/hooks/useLoad";
import {
  argKey,
  idle,
  markFailed,
  markPending,
  markSucceeded,
  type AsyncState,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";

/**
 * Loads into the page and not into the store, so that nothing is left when the page closes. For
 * personal data that a person typed or searched, and for what must never be shown from before.
 */
export function usePageLoad<Data, Arg>(
  work: (arg: Arg) => Promise<Data>,
  /** null: there is nothing to ask yet. */
  arg: Arg | null,
  fallback: string,
): { state: AsyncState<Data>; reload: () => void } {
  const [state, setState] = useState<AsyncState<Data>>(idle);

  const reload = useLoad(async () => {
    if (arg === null) return setState(idle<Data>());
    const requestId = crypto.randomUUID();
    const change = (mark: (slot: AsyncState<Data>) => void, mine = true) =>
      setState((current) => {
        // A late answer to an older request.
        if (mine && current.requestId !== requestId) return current;
        const next = { ...current };
        mark(next);
        return next;
      });
    change((slot) => markPending(slot, requestId, argKey(arg)), false);
    try {
      const data = await work(arg);
      change((slot) => markSucceeded(slot, data, { key: argKey(arg), loadedAt: Date.now() }));
    } catch (error) {
      change((slot) => markFailed(slot, problemMessage(error, fallback)));
    }
  }, arg);

  return { state, reload };
}
