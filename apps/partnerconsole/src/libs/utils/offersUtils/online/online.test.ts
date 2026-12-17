import { describe, expect, it } from "vitest";
import { blankOnlineDraft, onlineProblem, toOnlineFormData } from "./online";

describe("online offers", () => {
  it("requires a code, a title, and a banner before a coupon can be created", () => {
    expect(onlineProblem(blankOnlineDraft(), true)?.message).toBe("Coupon code is required");
    expect(onlineProblem({ ...blankOnlineDraft(), code: "AB" }, true)?.message).toBe(
      "Use 4–20 letters, numbers, or hyphens",
    );
    const titled = {
      ...blankOnlineDraft(),
      code: "STORE10",
      title: "Store welcome",
      discountValue: "10",
    };
    expect(onlineProblem(titled, true)?.id).toBe("online-banner");
    const banner = new File([new Uint8Array([1])], "banner.png", { type: "image/png" });
    expect(onlineProblem({ ...titled, banner }, true)).toBeNull();
    expect(onlineProblem({ ...titled, banner, discountValue: "-5" }, true)?.message).toBe(
      "Discount must be greater than zero",
    );
    expect(onlineProblem({ ...titled, banner, maxRedemptions: "99999999999" }, true)?.message).toBe(
      "Use limit is invalid",
    );
  });

  it("sends the coupon as JSON and keeps the banner optional on edit", async () => {
    const body = toOnlineFormData({
      ...blankOnlineDraft(),
      code: "store10",
      title: "Store welcome",
      discountValue: "10",
      maxDiscount: "",
      active: false,
    });
    const part = body.get("coupon");
    const coupon = JSON.parse(await (part as Blob).text()) as { code: string; active: boolean };
    expect(coupon.code).toBe("STORE10");
    expect(coupon.active).toBe(false);
    expect(body.get("banner")).toBeNull();
  });
});
