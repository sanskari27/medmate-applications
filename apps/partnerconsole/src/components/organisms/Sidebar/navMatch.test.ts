import { describe, expect, it } from "vitest";
import { activeNavItem, isNavActive } from "./navMatch";

describe("navMatch", () => {
  it("prefers the longest matching path", () => {
    expect(isNavActive("/sales", "/sales")).toBe(true);
    expect(isNavActive("/sales", "/sales/1")).toBe(true);
    expect(isNavActive("/sales", "/patients")).toBe(false);
    const items = [{ path: "/sales" }, { path: "/sales/returns" }];
    expect(activeNavItem(items, "/sales/returns")?.path).toBe("/sales/returns");
    expect(activeNavItem(items, "/patients")).toBeUndefined();
  });
});
