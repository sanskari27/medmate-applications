import { describe, expect, it } from "vitest";
import { ctaLabel, noticeWhen, parseStreamEvent, readSseChunk } from "./model";

describe("notification utils", () => {
  it("labels each notice type and formats the time", () => {
    expect(ctaLabel("order_new")).toBe("Open order");
    expect(ctaLabel("rider_arrived")).toBe("Open order");
    expect(ctaLabel("still_looking")).toBe("Open order");
    expect(ctaLabel("support_reply")).toBe("Open ticket");
    expect(ctaLabel("support_resolved")).toBe("Open ticket");
    expect(ctaLabel("stock_low")).toBe("Open inventory");
    expect(ctaLabel("stock_out")).toBe("Open inventory");
    expect(ctaLabel("stock_expiring")).toBe("Open inventory");
    expect(ctaLabel("stock_expired")).toBe("Open inventory");
    expect(ctaLabel("payout_bank")).toBe("Open payouts");
    expect(ctaLabel("other")).toBeNull();

    const now = Date.parse("2026-06-01T12:00:00Z");
    expect(noticeWhen("nope", now)).toBe("nope");
    expect(noticeWhen("2026-06-01T12:00:00Z", now)).toBe("Just now");
    expect(noticeWhen("2026-06-01T11:50:00Z", now)).toBe("10 min ago");
    expect(noticeWhen("2026-06-01T09:00:00Z", now)).toBe("3 hr ago");
    expect(noticeWhen("2026-05-30T12:00:00Z", now)).toBe("2 d ago");
  });

  it("parses stream payloads and sse chunks", () => {
    expect(parseStreamEvent("nope")).toBeNull();
    expect(parseStreamEvent("null")).toBeNull();
    expect(parseStreamEvent(JSON.stringify({ type: "notification.created" }))).toBeNull();
    expect(
      parseStreamEvent(
        JSON.stringify({
          type: "notification.created",
          notification: { id: "n1" },
        }),
      ),
    ).toMatchObject({ type: "notification.created" });
    expect(parseStreamEvent(JSON.stringify({ type: "notification.cleared" }))).toEqual({
      type: "notification.cleared",
      ids: [],
      all: false,
    });
    expect(
      parseStreamEvent(JSON.stringify({ type: "notification.cleared", ids: ["n1"], all: true })),
    ).toEqual({ type: "notification.cleared", ids: ["n1"], all: true });
    expect(parseStreamEvent(JSON.stringify({ type: "other" }))).toBeNull();

    expect(readSseChunk(': ping\n\ndata: {"a":1}\n\nrest')).toEqual({
      events: ['{"a":1}'],
      rest: "rest",
    });
    expect(readSseChunk("data:\n\n")).toEqual({ events: [], rest: "" });
    expect(readSseChunk("")).toEqual({ events: [], rest: "" });
  });
});
