import { describe, expect, it } from "vitest";
import { entryName, singular } from "./entryName";

describe("entryName", () => {
  it("singularizes a plural label and lowercases the first letter", () => {
    expect(singular("Cities")).toBe("City");
    expect(singular("Riders")).toBe("Rider");
    expect(singular("Stock")).toBe("Stock");
    expect(entryName("Pharmacies")).toBe("pharmacy");
    expect(entryName("stock")).toBe("stock");
  });
});
