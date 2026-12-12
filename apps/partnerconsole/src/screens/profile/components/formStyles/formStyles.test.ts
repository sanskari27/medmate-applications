import { describe, expect, it, vi } from "vitest";
import { areaClass, cardClass, onValue } from "./formStyles";

describe("formStyles", () => {
  it("forwards an input value", () => {
    expect(cardClass).toContain("rounded");
    expect(areaClass).toContain("resize");
    const onChange = vi.fn();
    onValue(onChange)({ target: { value: "Ada" } } as never);
    expect(onChange).toHaveBeenCalledWith("Ada");
  });
});
