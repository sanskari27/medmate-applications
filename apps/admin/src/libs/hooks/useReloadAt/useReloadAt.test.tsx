import { renderHook } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { LOOK_EVERY, useReloadAt } from "./useReloadAt";

let hidden = false;
Object.defineProperty(document, "hidden", { configurable: true, get: () => hidden });

afterEach(() => {
  vi.useRealTimers();
  hidden = false;
});

describe("useReloadAt", () => {
  // fix round 1, web minor 3
  it("loads when the time has come, and not before or in a hidden tab", () => {
    vi.useFakeTimers({ now: Date.parse("2026-12-24T04:00:00Z") });
    const reload = vi.fn();
    const view = renderHook(({ at }) => useReloadAt(reload, at), {
      initialProps: { at: "2026-12-24T05:00:00Z" as string | null },
    });
    vi.advanceTimersByTime(3_600_000 - LOOK_EVERY);
    expect(reload).not.toHaveBeenCalled();
    hidden = true;
    vi.advanceTimersByTime(LOOK_EVERY);
    expect(reload).not.toHaveBeenCalled();
    hidden = false;
    vi.advanceTimersByTime(LOOK_EVERY);
    expect(reload).toHaveBeenCalledTimes(1);
    // The clock of the server is behind, so its answer still names this time.
    vi.advanceTimersByTime(LOOK_EVERY);
    expect(reload).toHaveBeenCalledTimes(2);
    view.rerender({ at: null });
    vi.advanceTimersByTime(10 * LOOK_EVERY);
    expect(reload).toHaveBeenCalledTimes(2);
  });
});
