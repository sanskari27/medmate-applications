import { useEffect } from "react";

/** How often the page looks whether the time has come, and asks again while nothing changed. */
export const LOOK_EVERY = 15_000;

/**
 * Loads the page again when a time that it shows has come, for example the end of a suspension.
 * It looks at the clock and not at one timer, because a sleeping computer stops timers. It goes on
 * until the server answers without this time, because the two clocks can differ.
 */
export function useReloadAt(reload: () => void, at: string | null | undefined) {
  useEffect(() => {
    if (!at) return;
    const due = Date.parse(at);
    const timer = window.setInterval(() => {
      if (!document.hidden && Date.now() >= due) reload();
    }, LOOK_EVERY);
    return () => window.clearInterval(timer);
  }, [reload, at]);
}
