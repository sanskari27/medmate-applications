import { useState } from "react";
import { Button, Field, Input, Stack, Text } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { useLoad } from "@/libs/hooks/useLoad";
import type { CouponDraft, PharmacyScope } from "@/libs/utils/coupons/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { searchCouponPharmacies, selectCouponPharmacies } from "@/store/slices/coupons";

type Props = {
  draft: CouponDraft;
  invalidId: string | null;
  patch: (next: Partial<CouponDraft>) => void;
};

/** Loads the pharmacies only after "Selected pharmacies" is chosen. */
function PharmacyChoice({ draft, invalidId, patch }: Props) {
  const [page, setPage] = useState(1);
  const [filter, setFilter] = useState("");
  const dispatch = useAppDispatch();
  const pharmacies = useAppSelector(selectCouponPharmacies);
  const query = { page, size: 20 };
  useLoad(() => dispatch(searchCouponPharmacies(query)), query);

  const packet = pharmacies.data;
  const rows = !packet ? [] : Array.isArray(packet) ? packet : packet.owners;
  const total = !packet ? 0 : Array.isArray(packet) ? packet.length : packet.total;
  const needle = filter.trim().toLowerCase();
  const owners = rows.filter(
    (owner) => !needle || (owner.name ?? owner.phone).toLowerCase().includes(needle),
  );
  const pages = Math.max(1, Math.ceil(total / 20));

  function toggle(id: string) {
    patch({
      pharmacyIds: draft.pharmacyIds.includes(id)
        ? draft.pharmacyIds.filter((item) => item !== id)
        : [...draft.pharmacyIds, id],
    });
  }

  return (
    <div role="search">
      <Field label="Find a pharmacy" htmlFor="coupon-pharmacy-filter">
        <Input
          id="coupon-pharmacy-filter"
          name="pharmacyFilter"
          type="search"
          autoComplete="off"
          aria-invalid={invalidId === "coupon-pharmacy-filter"}
          value={filter}
          onChange={(event) => setFilter(event.target.value)}
        />
      </Field>
      <Text className="mt-2 text-[12.5px] text-muted">
        {draft.pharmacyIds.length === 1
          ? "1 pharmacy selected"
          : `${draft.pharmacyIds.length} pharmacies selected`}
      </Text>
      {pharmacies.status === "failed" ? (
        <Notice tone="bad">Could not load pharmacies</Notice>
      ) : null}
      <div className="mt-2 grid gap-2" role="group" aria-label="Pharmacies">
        {owners.map((owner) => (
          <label key={owner.pharmacyId} className="flex items-center gap-2 text-[13.5px] text-ink">
            <input
              type="checkbox"
              name="pharmacyIds"
              value={owner.pharmacyId}
              className="size-4 accent-mid"
              checked={draft.pharmacyIds.includes(owner.pharmacyId)}
              onChange={() => toggle(owner.pharmacyId)}
            />
            {owner.name ?? owner.phone}
          </label>
        ))}
      </div>
      <Stack direction="row" className="mt-2 justify-end gap-2">
        <Button
          type="button"
          size="sm"
          variant="ghost"
          disabled={page <= 1}
          onClick={() => setPage((current) => current - 1)}
        >
          Previous pharmacies
        </Button>
        <Button
          type="button"
          size="sm"
          variant="ghost"
          disabled={page >= pages}
          onClick={() => setPage((current) => current + 1)}
        >
          Next pharmacies
        </Button>
      </Stack>
    </div>
  );
}

export function PharmacyFields(props: Props) {
  const { draft, patch } = props;
  return (
    <>
      <fieldset className="grid gap-2 border-0 p-0">
        <legend className="mb-1 text-[13px] font-bold text-dark">Pharmacies</legend>
        <label className="flex items-center gap-2 text-[13.5px] text-ink">
          <input
            type="radio"
            name="pharmacyScope"
            value="all"
            className="size-4 accent-mid"
            checked={draft.pharmacyScope === "all"}
            onChange={() => patch({ pharmacyScope: "all" satisfies PharmacyScope })}
          />
          Every pharmacy
        </label>
        <label className="flex items-center gap-2 text-[13.5px] text-ink">
          <input
            type="radio"
            name="pharmacyScope"
            value="selected"
            className="size-4 accent-mid"
            checked={draft.pharmacyScope === "selected"}
            onChange={() => patch({ pharmacyScope: "selected" satisfies PharmacyScope })}
          />
          Selected pharmacies
        </label>
      </fieldset>
      {draft.pharmacyScope === "selected" ? <PharmacyChoice {...props} /> : null}
    </>
  );
}
