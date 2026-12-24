import { act, renderHook } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, useLocation, useNavigate } from "react-router-dom";
import { describe, expect, it } from "vitest";
import { useQueueNext } from "./useQueueNext";

function open(ids: () => Promise<string[]>, state?: unknown) {
  return renderHook(() => ({ next: useQueueNext("/reviews", ids), location: useLocation() }), {
    wrapper: ({ children }: { children: ReactNode }) => (
      <MemoryRouter initialEntries={[{ pathname: "/reviews/a", state }]}>{children}</MemoryRouter>
    ),
  });
}

describe("useQueueNext", () => {
  // 04 rule 3
  it("opens the next oldest item that is still open", async () => {
    const from = "/reviews?page=2";
    const { result } = open(async () => ["a", "b"], { from });
    await act(() => result.current.next("a", "Care Pharmacy is approved."));
    expect(result.current.location.pathname).toBe("/reviews/b");
    expect(result.current.location.state).toEqual({
      from,
      notice: "Care Pharmacy is approved. This is the next one.",
    });
  });

  it("goes back to the list when nothing waits", async () => {
    const { result } = open(async () => ["a"], { from: "/reviews?page=2" });
    await act(() => result.current.next("a", "Approved."));
    expect(result.current.location.search).toBe("?page=2");
    expect(result.current.location.state).toMatchObject({ notice: "Approved." });
  });

  it("goes back to the list when the next item cannot be loaded", async () => {
    const { result } = open(async () => {
      throw new Error("down");
    });
    await act(() => result.current.next("a", "Approved."));
    expect(result.current.location.pathname).toBe("/reviews");
  });

  it("moves nobody who opened another page before the answer came", async () => {
    let answer = (_ids: string[]) => {};
    const { result, unmount } = renderHook(
      () => ({
        next: useQueueNext("/reviews", () => new Promise((resolve) => (answer = resolve))),
        go: useNavigate(),
        location: useLocation(),
      }),
      {
        wrapper: ({ children }: { children: ReactNode }) => (
          <MemoryRouter initialEntries={["/reviews/a"]}>{children}</MemoryRouter>
        ),
      },
    );
    const late = result.current.next("a", "Approved.");
    act(() => void result.current.go("/orders/o-1"));
    await act(async () => {
      answer(["b"]);
      await late;
    });
    expect(result.current.location.pathname).toBe("/orders/o-1");
    unmount();
  });
});
