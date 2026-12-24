import { Field, Input } from "@medmate/ui";
import type { CouponDraft } from "@/libs/utils/coupons/model";

export function LimitFields({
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
      <Field label="Minimum order" htmlFor="coupon-minimum" hint="Leave blank for no minimum">
        <Input
          id="coupon-minimum"
          name="minOrder"
          inputMode="decimal"
          autoComplete="off"
          value={draft.minOrder}
          onChange={(event) => patch({ minOrder: event.target.value })}
        />
      </Field>
      <Field label="Starts" htmlFor="coupon-starts" hint="Leave blank to start immediately">
        <Input
          id="coupon-starts"
          name="startsAt"
          type="datetime-local"
          aria-invalid={invalidId === "coupon-starts"}
          value={draft.startsAt}
          onChange={(event) => patch({ startsAt: event.target.value })}
        />
      </Field>
      <Field label="Ends" htmlFor="coupon-ends" hint="Leave blank for no expiry">
        <Input
          id="coupon-ends"
          name="endsAt"
          type="datetime-local"
          aria-invalid={invalidId === "coupon-ends"}
          value={draft.endsAt}
          onChange={(event) => patch({ endsAt: event.target.value })}
        />
      </Field>
      <Field label="Total uses" htmlFor="coupon-uses" hint="Leave blank for unlimited">
        <Input
          id="coupon-uses"
          name="maxRedemptions"
          inputMode="numeric"
          autoComplete="off"
          aria-invalid={invalidId === "coupon-uses"}
          value={draft.maxRedemptions}
          onChange={(event) => patch({ maxRedemptions: event.target.value })}
        />
      </Field>
      <Field
        label="Uses per customer"
        htmlFor="coupon-per-customer"
        hint="Leave blank for unlimited"
      >
        <Input
          id="coupon-per-customer"
          name="maxPerCustomer"
          inputMode="numeric"
          autoComplete="off"
          aria-invalid={invalidId === "coupon-per-customer"}
          value={draft.maxPerCustomer}
          onChange={(event) => patch({ maxPerCustomer: event.target.value })}
        />
      </Field>
    </>
  );
}
