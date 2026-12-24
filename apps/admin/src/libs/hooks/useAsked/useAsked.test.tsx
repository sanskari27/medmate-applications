import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { useAsked } from "./useAsked";

afterEach(cleanup);

const CHANGED = /^This changed while the question was open/;

function show(first: { record: string; busy?: boolean; error?: string | null }) {
  const clear = vi.fn();
  const view = renderHook(
    ({ record, busy = false, error = null }: typeof first) =>
      useAsked<"approve">({ busy, error, clear }, () => ({ record })),
    { initialProps: first },
  );
  return { ...view, clear, now: () => view.result.current };
}

// fix round 2, N-1
describe("useAsked", () => {
  it("keeps the dialog when the same record loads again", () => {
    const { now, rerender, clear } = show({ record: "one" });
    act(() => now().ask("approve"));
    expect(clear).toHaveBeenCalledTimes(1);
    rerender({ record: "one", error: "Refused" });
    expect(now()).toMatchObject({ asked: "approve", problem: null, moved: false });
    act(() => now().close());
    expect(now()).toMatchObject({ asked: null, problem: "Refused" });
  });

  it("closes the dialog when another record stands under it, and says so", () => {
    const { now, rerender } = show({ record: "one" });
    act(() => now().ask("approve"));
    rerender({ record: "two" });
    expect(now()).toMatchObject({ asked: null, moved: true });
    expect(now().problem).toMatch(CHANGED);
    // It does not open again by itself.
    rerender({ record: "one" });
    expect(now().asked).toBeNull();
    act(() => now().ask("approve"));
    expect(now()).toMatchObject({ asked: "approve", problem: null, moved: false });
    act(() => now().close());
    expect(now().problem).toBeNull();
  });

  it("waits for the answer of a running action, and shows its error first", () => {
    const { now, rerender } = show({ record: "one" });
    act(() => now().ask("approve"));
    rerender({ record: "two", busy: true });
    expect(now().asked).toBe("approve");
    rerender({ record: "two", error: "Refused" });
    expect(now()).toMatchObject({ asked: null, moved: true, problem: "Refused" });
  });
});
