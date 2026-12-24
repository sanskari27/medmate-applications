import { useCallback, useEffect, useRef } from "react";
import { argKey } from "@/libs/types/asyncState";

/** 04 rule 5: queues refresh every 30 seconds. */
export const QUEUE_REFRESH = 30_000;

/**
 * Loads now and each time the argument changes, and answers a function that loads again.
 * With `every`, it also loads at that interval, but not while the browser tab is hidden.
 */
export function useLoad(load: () => unknown, arg?: unknown, every?: number): () => void {
  const latest = useRef(load);
  latest.current = load;
  const reload = useCallback(() => void latest.current(), []);
  const key = argKey(arg);

  useEffect(() => {
    reload();
  }, [reload, key]);

  useEffect(() => {
    if (!every) return;
    let last = Date.now();
    function tick() {
      // A timer can fire a little early, and coming back to the tab must not load twice.
      if (document.hidden || Date.now() - last < every! - 1000) return;
      last = Date.now();
      reload();
    }
    const timer = window.setInterval(tick, every);
    document.addEventListener("visibilitychange", tick);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", tick);
    };
  }, [reload, every]);

  return reload;
}
