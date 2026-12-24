import { describe, expect, it } from "vitest";
import { activeNavPath } from "./navMatch";

const paths = ["/orders", "/orders?status=STUCK", "/support", "/support/faqs"];

describe("activeNavPath", () => {
  it.each([
    ["/orders", "", "/orders"],
    ["/orders", "?status=DELIVERED", "/orders"],
    ["/orders", "?page=2&status=STUCK", "/orders?status=STUCK"],
    ["/orders/a", "?status=STUCK", "/orders"],
    ["/support/faqs", "", "/support/faqs"],
    ["/support/cases/a", "", "/support"],
    ["/ordersheet", "", undefined],
  ])("%s%s belongs to %s", (pathname, search, path) => {
    expect(activeNavPath(paths, pathname, search)).toBe(path);
  });
});
