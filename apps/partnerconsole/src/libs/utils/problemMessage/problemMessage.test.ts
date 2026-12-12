import { describe, expect, it } from "vitest";
import { actionError, problemMessage } from "./problemMessage";

describe("problemMessage", () => {
  it("reads a problem detail, a reject string, or the fallback", () => {
    expect(problemMessage("Closed", "fallback")).toBe("Closed");
    expect(problemMessage("", "fallback")).toBe("fallback");
    expect(problemMessage(null, "fallback")).toBe("fallback");
    expect(problemMessage({ data: '{"detail":"From json"}' }, "fallback")).toBe("From json");
    expect(problemMessage({ data: "not-json" }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: { detail: "From data" } }, "fallback")).toBe("From data");
    expect(problemMessage({ data: { detail: "" } }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: { other: true } }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: null }, "fallback")).toBe("fallback");
    expect(problemMessage({ detail: "Direct" }, "fallback")).toBe("Direct");
    expect(problemMessage({ detail: "" }, "fallback")).toBe("fallback");
    expect(problemMessage({ detail: 12 }, "fallback")).toBe("fallback");
    expect(problemMessage({}, "fallback")).toBe("fallback");
    expect(actionError({ meta: { requestStatus: "fulfilled" } }, "fallback")).toBeNull();
    expect(
      actionError({ meta: { requestStatus: "rejected" }, payload: "Closed" }, "fallback"),
    ).toBe("Closed");
    expect(actionError({ meta: { requestStatus: "rejected" } }, "fallback")).toBe("fallback");
  });
});
