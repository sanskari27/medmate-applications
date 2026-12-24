import { useEffect, useRef } from "react";
import { useLocation, useNavigate } from "react-router-dom";

/**
 * 04 rule 3: after a decision, the next oldest open item appears. Without one, the list opens.
 * `open` loads the ids of the oldest open items. Two are enough, because one can be the item
 * that was just decided. Nothing moves when the person has already left the decided record.
 */
export function useQueueNext(
  list: string,
  open: () => Promise<string[]>,
  /** Where one item opens, when it is not under the list. */
  records = list,
) {
  const navigate = useNavigate();
  const { pathname, state } = useLocation();
  const from = (state as { from?: string } | null)?.from;
  const place = useRef<string | null>(null);
  useEffect(() => {
    place.current = pathname;
    return () => {
      place.current = null;
    };
  }, [pathname]);
  return async (decided: string, notice: string) => {
    // The decision is saved. A failed lookup must not look like a failed decision.
    const ids = await open().catch((): string[] => []);
    if (place.current !== pathname) return;
    const next = ids.find((id) => id !== decided);
    navigate(next ? `${records}/${encodeURIComponent(next)}` : (from ?? list), {
      replace: true,
      state: { from, notice: next ? `${notice} This is the next one.` : notice },
    });
  };
}
