import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { argKey, idle, type AsyncState } from "@/libs/types/asyncState";
import { Loaded } from "./PageStates";

let online = true;
Object.defineProperty(navigator, "onLine", { configurable: true, get: () => online });

function connection(next: boolean) {
  online = next;
  act(() => void window.dispatchEvent(new Event(next ? "online" : "offline")));
}

afterEach(() => {
  cleanup();
  online = true;
});

function show(state: AsyncState<string>, options: { arg?: unknown; keep?: boolean } = {}) {
  const onRetry = vi.fn();
  const view = render(
    <Loaded
      state={state}
      loading="Loading orders"
      failed="Could not load orders"
      onRetry={onRetry}
      {...options}
    >
      {(data) => <p>{data}</p>}
    </Loaded>,
  );
  const next = (state: AsyncState<string>) =>
    view.rerender(
      <Loaded
        state={state}
        loading="Loading orders"
        failed="Could not load orders"
        onRetry={onRetry}
        {...options}
      >
        {(data) => <p>{data}</p>}
      </Loaded>,
    );
  return { onRetry, next };
}

const mine: AsyncState<string> = { ...idle("Order A"), status: "succeeded", key: argKey("a") };

describe("Loaded", () => {
  it("shows the loading, the failed and the loaded state", () => {
    show(idle());
    expect(screen.getByRole("status").textContent).toContain("Loading orders");
    cleanup();
    const { onRetry } = show({ data: null, status: "failed", error: null });
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(onRetry).toHaveBeenCalled();
    expect(screen.getByText("Could not load orders")).toBeTruthy();
    cleanup();
    show(mine, { arg: "a" });
    expect(screen.getByText("Order A")).toBeTruthy();
  });

  it("never shows the data of another record", () => {
    show(mine, { arg: "b" });
    expect(screen.queryByText("Order A")).toBeNull();
    expect(screen.getByRole("status")).toBeTruthy();
    cleanup();
    show({ ...mine, status: "failed", error: "Down" }, { arg: "b", keep: true });
    expect(screen.queryByText("Order A")).toBeNull();
    expect(screen.getByText("Down")).toBeTruthy();
  });

  it("keeps the old rows of a list while the rows of a new filter load", () => {
    show({ ...mine, status: "loading" }, { arg: "b", keep: true });
    expect(screen.getByText("Order A").parentElement!.getAttribute("aria-busy")).toBe("true");
  });

  it("keeps the data and says so when only the refresh failed", () => {
    const { onRetry } = show({ ...mine, status: "failed", error: "Down" }, { arg: "a" });
    expect(screen.getByText("Order A")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toContain("Down. What you see is from before.");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(onRetry).toHaveBeenCalled();
  });

  it("keeps the error and the focus on its button while it tries again", () => {
    const failed: AsyncState<string> = { data: null, status: "failed", error: "Down" };
    const { onRetry, next } = show(failed);
    const button = screen.getByRole("button", { name: "Try again" });
    button.focus();
    next({ ...failed, status: "loading" });
    expect(screen.getByText("Down")).toBeTruthy();
    expect(document.activeElement).toBe(button);
    expect(button.textContent).toBe("Trying again");
    fireEvent.click(button);
    expect(onRetry).not.toHaveBeenCalled();
    next({ ...failed, status: "failed" });
    expect(document.activeElement).toBe(screen.getByRole("button", { name: "Try again" }));
  });

  it("keeps the notice above old data while it tries again", () => {
    const failed: AsyncState<string> = { ...mine, status: "failed", error: "Down" };
    const { next } = show(failed, { arg: "a" });
    const button = screen.getByRole("button", { name: "Try again" });
    button.focus();
    next({ ...failed, status: "loading" });
    expect(screen.getByRole("alert").textContent).toContain("Down.");
    expect(document.activeElement).toBe(button);
  });

  it("says that it is offline, and loads by itself when the connection is back", () => {
    const { onRetry } = show({ data: null, status: "failed", error: "Down" });
    connection(false);
    expect(screen.getByRole("alert").textContent).toContain("You are offline");
    connection(true);
    expect(onRetry).toHaveBeenCalledOnce();
    expect(screen.getByText("Down")).toBeTruthy();
  });

  it("says so also above rows that are on the screen, and loads them again", () => {
    const { onRetry } = show(mine, { arg: "a" });
    expect(screen.queryByText(/You are offline/)).toBeNull();
    connection(false);
    expect(screen.getByText(/You are offline\. What you see is from before\./)).toBeTruthy();
    expect(screen.getByText("Order A")).toBeTruthy();
    connection(true);
    expect(onRetry).toHaveBeenCalledOnce();
    expect(screen.queryByText(/You are offline/)).toBeNull();
  });

  it("does not touch the alert while it tries again, so that no reader repeats it", async () => {
    const down: AsyncState<string> = { data: null, status: "failed", error: "Down" };
    for (const state of [down, { ...mine, ...down, data: "Order A" }]) {
      const { next } = show(state, { arg: "a" });
      const changes: MutationRecord[] = [];
      const seen = new MutationObserver((list) => changes.push(...list));
      seen.observe(screen.getByRole("alert"), {
        attributes: true,
        characterData: true,
        childList: true,
        subtree: true,
      });
      next({ ...state, status: "loading" });
      expect(screen.getByRole("button", { name: "Trying again" })).toBeTruthy();
      next(state);
      expect(changes.concat(seen.takeRecords())).toEqual([]);
      seen.disconnect();
      cleanup();
    }
  });
});
