import { act, renderHook } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { useAction } from "./useAction";

describe("useAction", () => {
  it("runs one action at a time and keeps the result", async () => {
    const { result } = renderHook(() => useAction());
    let finish!: (amount: string) => void;
    const second = vi.fn();
    let first!: Promise<boolean>;
    act(() => {
      first = result.current.run(
        () => new Promise<string>((resolve) => (finish = resolve)),
        (amount) => `${amount} saved.`,
      );
    });
    expect(result.current.busy).toBe(true);
    await act(async () => expect(await result.current.run(second)).toBe(false));
    expect(second).not.toHaveBeenCalled();
    await act(async () => {
      finish("₹5.00");
      expect(await first).toBe(true);
    });
    expect(result.current).toMatchObject({ busy: false, error: null, notice: "₹5.00 saved." });
    act(() => result.current.clear());
    expect(result.current.notice).toBeNull();
    await act(() => result.current.run(async () => 1, "Done."));
    expect(result.current.notice).toBe("Done.");
    await act(() => result.current.run(async () => 1));
    expect(result.current.notice).toBeNull();
  });

  it("keeps the reason of a failure, and allows another try", async () => {
    const { result } = renderHook(() => useAction("Could not cancel"));
    await act(async () => {
      expect(await result.current.run(() => Promise.reject("Already delivered"))).toBe(false);
    });
    expect(result.current).toMatchObject({ busy: false, error: "Already delivered" });
    await act(() => result.current.run(() => Promise.reject(new Error("x"))));
    expect(result.current.error).toBe("Could not cancel");
  });
});
