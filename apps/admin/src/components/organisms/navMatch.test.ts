import { describe, expect, it } from "vitest";
import { activeNavItem, isNavActive } from "./navMatch";

const items = [{ path: "/orders" }, { path: "/orders/open" }, { path: "/riders" }];

describe("navMatch", () => {
  it("matches a path and its children, and prefers the longest match", () => {
    expect(isNavActive("/orders", "/orders")).toBe(true);
    expect(isNavActive("/orders", "/orders/1")).toBe(true);
    expect(isNavActive("/orders", "/order")).toBe(false);
    expect(activeNavItem(items, "/orders/open/1")?.path).toBe("/orders/open");
    expect(activeNavItem(items, "/pharmacies")).toBeUndefined();
  });
});
