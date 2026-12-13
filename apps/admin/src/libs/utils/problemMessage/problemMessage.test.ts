import { describe, expect, it } from "vitest";
import { problemMessage } from "./problemMessage";

describe("problemMessage", () => {
  it("uses the problem detail sentence", () => {
    expect(
      problemMessage({ detail: "Pharmacy owners are not available", status: 403 }, "fallback"),
    ).toBe("Pharmacy owners are not available");
    expect(problemMessage({ data: { detail: "Code was not accepted" } }, "fallback")).toBe(
      "Code was not accepted",
    );
  });

  it("keeps a fallback when the body has no detail", () => {
    expect(problemMessage({ detail: "", status: 500 }, "Could not load staff")).toBe(
      "Could not load staff",
    );
    expect(problemMessage("Could not save this user", "fallback")).toBe("Could not save this user");
  });

  it("reads a json string and ignores empty bodies", () => {
    expect(problemMessage({ data: '  {"detail":"from json"}  ' }, "fallback")).toBe("from json");
    expect(problemMessage({ data: "   " }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: "not json" }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: { detail: "" } }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: { other: 1 } }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: null }, "fallback")).toBe("fallback");
    expect(problemMessage({ data: 1 }, "fallback")).toBe("fallback");
    expect(problemMessage({ detail: 4 }, "fallback")).toBe("fallback");
    expect(problemMessage("", "fallback")).toBe("fallback");
    expect(problemMessage(null, "fallback")).toBe("fallback");
    expect(problemMessage({ data: '{"detail":""}' }, "fallback")).toBe("fallback");
    expect(
      problemMessage(
        { success: false, data: null, message: "Closed for the day", code: "CLOSED" },
        "fallback",
      ),
    ).toBe("Closed for the day");
    expect(
      problemMessage(
        { data: { success: false, message: "Closed for the day", data: null, code: "CLOSED" } },
        "fallback",
      ),
    ).toBe("Closed for the day");
    expect(
      problemMessage({ data: '  {"success":false,"message":"Closed for the day"}  ' }, "fallback"),
    ).toBe("Closed for the day");
    expect(
      problemMessage({ success: false, message: "", detail: "From problem" }, "fallback"),
    ).toBe("From problem");
    expect(problemMessage({ message: "Not a failure", detail: "From problem" }, "fallback")).toBe(
      "From problem",
    );
  });
});
