import { describe, expect, it } from "vitest";
import { blankDraft, draftIsValid, draftProblem, payload } from "./model";

describe("offer draft", () => {
  it("defaults a one-week window", () => {
    const draft = blankDraft(new Date("2026-12-08T10:15:30"));
    expect(draft.startsAt).toBe("2026-12-08T10:15");
    expect(draft.endsAt).toBe("2026-12-15T10:15");
    expect(draftIsValid({ ...draft, title: "Sale", code: "SALE10" })).toBe(true);
  });

  it("refuses percent discounts above 100", () => {
    const draft = {
      ...blankDraft(),
      title: "Too much",
      code: "BIG150",
      type: "pct" as const,
      value: "150",
    };
    expect(draftProblem(draft)).toBe("Percent discount cannot exceed 100");
    expect(draftIsValid(draft)).toBe(false);
  });

  it("requires start and end", () => {
    const draft = { ...blankDraft(), title: "Sale", code: "SALE10", startsAt: "", endsAt: "" };
    expect(draftProblem(draft)).toBe("Start is required");
  });

  it("serializes the window as ISO timestamps", () => {
    const draft = {
      ...blankDraft(new Date("2026-12-08T10:15:00")),
      title: "Sale",
      code: "sale10",
      value: "12.5",
    };
    const body = payload(draft);
    expect(body.code).toBe("SALE10");
    expect(body.value).toBe(12.5);
    expect(body.startsAt).toBe(new Date(draft.startsAt).toISOString());
    expect(body.endsAt).toBe(new Date(draft.endsAt).toISOString());
  });
});
