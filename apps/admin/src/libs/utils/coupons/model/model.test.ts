import { describe, expect, it } from "vitest";
import {
  couponJson,
  couponProblem,
  discountLabel,
  draftFrom,
  toFormData,
  usesLabel,
  windowLabel,
  type CouponDetail,
  type CouponDraft,
} from "./model";

function draft(overrides: Partial<CouponDraft> = {}): CouponDraft {
  return {
    code: "SAVE10",
    title: "Save",
    discountType: "pct",
    discountValue: "10",
    maxDiscount: "50",
    minOrder: "100",
    startsAt: "2026-01-02T10:00",
    endsAt: "2026-02-02T10:00",
    maxRedemptions: "5",
    maxPerCustomer: "1",
    pharmacyScope: "all",
    pharmacyIds: [],
    active: true,
    banner: new File([new Uint8Array([1])], "banner.png", { type: "image/png" }),
    ...overrides,
  };
}

const coupon: CouponDetail = {
  id: "c1",
  code: "SAVE10",
  title: "Save",
  discountType: "flat",
  discountValue: "10.00",
  maxDiscount: null,
  minOrder: null,
  startsAt: "not-a-date",
  endsAt: "2026-02-02T10:00:00Z",
  maxRedemptions: null,
  maxPerCustomer: 2,
  pharmacyScope: "selected",
  pharmacyIds: ["p1"],
  active: false,
  redemptions: 1,
  banner: { contentType: "image/png", url: "https://cdn.example/b.png" },
  createdAt: "2026-01-01T00:00:00Z",
  updatedAt: "2026-01-01T00:00:00Z",
};

describe("coupon drafts", () => {
  it("reports each invalid field", () => {
    expect(couponProblem(draft({ code: " " }), true)?.message).toBe("Coupon code is required");
    expect(couponProblem(draft({ title: " " }), true)?.message).toBe("Title is required");
    expect(couponProblem(draft({ discountValue: " " }), true)?.message).toBe(
      "Discount must be greater than zero",
    );
    expect(couponProblem(draft({ discountValue: "nope" }), true)?.message).toBe(
      "Discount must be greater than zero",
    );
    expect(couponProblem(draft({ discountValue: "0" }), true)?.message).toBe(
      "Discount must be greater than zero",
    );
    expect(couponProblem(draft({ maxRedemptions: "0" }), true)?.message).toBe(
      "Use limit is invalid",
    );
    expect(couponProblem(draft({ maxPerCustomer: "no" }), true)?.message).toBe(
      "Per-customer limit is invalid",
    );
    expect(couponProblem(draft({ startsAt: "not-a-date" }), true)?.message).toBe(
      "Start is invalid",
    );
    expect(couponProblem(draft({ endsAt: "not-a-date" }), true)?.message).toBe("End is invalid");
    expect(
      couponProblem(draft({ startsAt: "2026-02-02T10:00", endsAt: "2026-01-02T10:00" }), true)
        ?.message,
    ).toBe("End must be after the start");
    expect(
      couponProblem(draft({ pharmacyScope: "selected", pharmacyIds: [] }), true)?.message,
    ).toBe("Choose at least one pharmacy");
    expect(couponProblem(draft({ banner: null }), true)?.message).toBe("Banner is required");
    expect(
      couponProblem(
        draft({ banner: new File([new Uint8Array([1])], "a.txt", { type: "text/plain" }) }),
        false,
      )?.message,
    ).toBe("Banner must be an image");
    expect(
      couponProblem(draft({ banner: null, maxRedemptions: "", maxPerCustomer: "" }), false),
    ).toBeNull();
  });

  it("builds json, form data, and labels", async () => {
    expect(draftFrom(null).code).toBe("");
    expect(draftFrom(coupon).pharmacyIds).toEqual(["p1"]);
    expect(draftFrom({ ...coupon, startsAt: "2026-01-02T10:00:00Z" }).startsAt).toMatch(/T/);
    const json = couponJson(
      draft({ discountType: "flat", pharmacyScope: "selected", pharmacyIds: ["p1"] }),
    );
    expect(json.maxDiscount).toBeNull();
    expect(json.pharmacyIds).toEqual(["p1"]);
    expect(
      couponJson(draft({ startsAt: "", endsAt: "", minOrder: " ", maxDiscount: " " })).startsAt,
    ).toBeNull();
    const body = toFormData(draft());
    expect(body.get("banner")).toBeInstanceOf(File);
    expect(toFormData(draft({ banner: null })).get("banner")).toBeNull();
    expect(
      discountLabel({ discountType: "pct", discountValue: "10.00", maxDiscount: "50.00" }),
    ).toBe("10% up to ₹50");
    expect(discountLabel({ discountType: "pct", discountValue: "10.00", maxDiscount: null })).toBe(
      "10%",
    );
    expect(discountLabel({ discountType: "flat", discountValue: "10.00", maxDiscount: null })).toBe(
      "₹10",
    );
    expect(windowLabel(null, null)).toBe("Always");
    expect(windowLabel("2026-01-02T10:00:00Z", null)).toContain("No end");
    expect(windowLabel(null, "2026-02-02T10:00:00Z")).toContain("Now");
    expect(windowLabel("not-a-date", "also-bad")).toContain("not-a-date");
    expect(usesLabel(3, null)).toBe("3");
    expect(usesLabel(3, 5)).toBe("3 / 5");
  });
});
