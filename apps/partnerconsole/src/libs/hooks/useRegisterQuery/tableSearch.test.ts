import { afterEach, describe, expect, it } from "vitest";
import {
  persistableSearch,
  readTableSearch,
  rememberedHref,
  tablePath,
  writeTableSearch,
} from "./tableSearch";

afterEach(() => {
  sessionStorage.clear();
});

describe("tableSearch", () => {
  it("keeps list paths and drops receipt ids from the saved query", () => {
    expect(tablePath("/sales")).toBe("/sales");
    expect(tablePath("/sales/INV-1")).toBe("/sales");
    expect(tablePath("/purchases/pur-1")).toBe("/purchases");
    expect(tablePath("/patients")).toBe("/patients");
    expect(persistableSearch(new URLSearchParams("q=ada&id=1&new=1&page=2"))).toBe("q=ada&page=2");
  });

  it("remembers a href and forgets an empty query", () => {
    expect(rememberedHref("/patients")).toBe("/patients");
    writeTableSearch("/sales/INV-1", new URLSearchParams("q=ada&id=9"));
    expect(readTableSearch("/sales")).toBe("q=ada");
    expect(rememberedHref("/sales")).toBe("/sales?q=ada");
    writeTableSearch("/sales", new URLSearchParams("id=9"));
    expect(readTableSearch("/sales")).toBe("");
    expect(rememberedHref("/sales")).toBe("/sales");
  });
});
