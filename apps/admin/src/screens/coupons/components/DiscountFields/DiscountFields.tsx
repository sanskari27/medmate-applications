import { Field, Input } from "@medmate/ui";
import type { CouponDraft, DiscountType } from "@/libs/utils/coupons/model";

export function DiscountFields({
  draft,
  invalidId,
  patch,
}: {
  draft: CouponDraft;
  invalidId: string | null;
  patch: (next: Partial<CouponDraft>) => void;
}) {
  return (
    <>
      <fieldset className="grid gap-2 border-0 p-0">
        <legend className="mb-1 text-[13px] font-bold text-dark">Discount type</legend>
        <label className="flex items-center gap-2 text-[13.5px] text-ink">
          <input
            type="radio"
            name="discountType"
            value="pct"
            className="size-4 accent-mid"
            checked={draft.discountType === "pct"}
            onChange={() => patch({ discountType: "pct" satisfies DiscountType })}
          />
          Percent
        </label>
        <label className="flex items-center gap-2 text-[13.5px] text-ink">
          <input
            type="radio"
            name="discountType"
            value="flat"
            className="size-4 accent-mid"
            checked={draft.discountType === "flat"}
            onChange={() => patch({ discountType: "flat" satisfies DiscountType, maxDiscount: "" })}
          />
          Flat rupees
        </label>
      </fieldset>
      <Field label="Discount" htmlFor="coupon-discount">
        <Input
          id="coupon-discount"
          name="discountValue"
          inputMode="decimal"
          autoComplete="off"
          required
          aria-invalid={invalidId === "coupon-discount"}
          value={draft.discountValue}
          onChange={(event) => patch({ discountValue: event.target.value })}
        />
      </Field>
      {draft.discountType === "pct" ? (
        <Field label="Maximum discount" htmlFor="coupon-cap" hint="Leave blank for no ceiling">
          <Input
            id="coupon-cap"
            name="maxDiscount"
            inputMode="decimal"
            autoComplete="off"
            value={draft.maxDiscount}
            onChange={(event) => patch({ maxDiscount: event.target.value })}
          />
        </Field>
      ) : null}
    </>
  );
}
