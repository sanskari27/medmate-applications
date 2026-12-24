import { act, renderHook } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { QUEUE_REFRESH, useLoad } from "./useLoad";

let hidden = false;
Object.defineProperty(document, "hidden", { configurable: true, get: () => hidden });

afterEach(() => {
  vi.useRealTimers();
  hidden = false;
});

describe("useLoad", () => {
  it("loads at the start, when the argument changes, and on request", () => {
    const load = vi.fn();
    const view = renderHook(({ id }) => useLoad(load, { id }), { initialProps: { id: "a" } });
    expect(load).toHaveBeenCalledTimes(1);
    view.rerender({ id: "a" });
    expect(load).toHaveBeenCalledTimes(1);
    view.rerender({ id: "b" });
    expect(load).toHaveBeenCalledTimes(2);
    act(() => view.result.current());
    expect(load).toHaveBeenCalledTimes(3);
  });

  // 04 rule 5
  it("refreshes a queue every 30 seconds, but not in a hidden tab", () => {
    vi.useFakeTimers();
    const load = vi.fn();
    const view = renderHook(() => useLoad(load, undefined, QUEUE_REFRESH));
    act(() => vi.advanceTimersByTime(30_000));
    expect(load).toHaveBeenCalledTimes(2);

    hidden = true;
    act(() => vi.advanceTimersByTime(90_000));
    expect(load).toHaveBeenCalledTimes(2);
    hidden = false;
    act(() => void document.dispatchEvent(new Event("visibilitychange")));
    expect(load).toHaveBeenCalledTimes(3);
    act(() => void document.dispatchEvent(new Event("visibilitychange")));
    expect(load).toHaveBeenCalledTimes(3);

    view.unmount();
    act(() => vi.advanceTimersByTime(60_000));
    expect(load).toHaveBeenCalledTimes(3);
  });
});
