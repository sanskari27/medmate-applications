import { act, cleanup, fireEvent, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../test-page";
import { appRoutes } from "./routeConfig";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const lists = appRoutes.filter(({ path }) => !path.includes("?"));

// 04 rule 5. The server answers with an error, so that the search bar is all that a list needs.
it("loads each list again with Enter on the same search, and stays on its page", async () => {
  const seen: string[] = [];
  for (const { path, element } of lists) {
    const calls = serve(() => json({ detail: "Try later." }, 500));
    const page = openPage(`${path}?page=3`, { [path]: element });
    await act(async () => {});
    for (const box of screen.queryAllByRole("searchbox")) {
      const before = calls.length;
      fireEvent.submit(box);
      await vi.waitFor(() => expect(calls.length, path).toBeGreaterThan(before));
      await act(async () => {});
      expect(page.address(), path).toBe(`${path}?page=3`);
      seen.push(path);
    }
    cleanup();
  }
  expect([...new Set(seen)]).toEqual([
    "/team-chat",
    "/orders",
    "/pharmacies",
    "/payouts",
    "/payouts/payments",
    "/rider-cash",
    "/cash-outs",
    "/catalog",
    "/inventory-prep",
    "/audit",
    "/sensitive-views",
    "/messages",
  ]);
});
