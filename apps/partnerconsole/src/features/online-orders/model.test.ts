import { describe, expect, it } from "vitest";
import { shortOrderId } from "./model";

describe("shortOrderId", () => {
  it("shows the first six characters of the order id", () => {
    expect(shortOrderId("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")).toBe("#AAAAAA");
    expect(shortOrderId("ab")).toBe("#AB");
    expect(shortOrderId("")).toBe("—");
  });
});
