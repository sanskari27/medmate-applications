import { Button, Field, Input } from "@medmate/ui";
import type {
  CatalogFilters as CatalogFilterValues,
  CatalogKind,
} from "@/libs/utils/catalog/model";

const selectClass =
  "w-full rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-[13.5px] text-ink outline-none hover:border-[#b9d0c2] focus:border-mid focus:shadow-focus";

export function CatalogFilters({
  kind,
  filters,
  onChoose,
  onClear,
}: {
  kind: CatalogKind;
  filters: CatalogFilterValues;
  onChoose: <Key extends keyof CatalogFilterValues>(
    key: Key,
    value: CatalogFilterValues[Key],
  ) => void;
  onClear: () => void;
}) {
  const busy =
    filters.displayName !== "" ||
    filters.prescription !== "" ||
    filters.form !== "" ||
    filters.medicineType !== "" ||
    filters.fmcgType !== "" ||
    filters.marketer !== "";

  return (
    <div className="rounded-xl border border-line bg-paper p-3 shadow-sm">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-6">
        <Field label="Display name" htmlFor="catalog-display-name">
          <select
            id="catalog-display-name"
            data-slot="select"
            className={selectClass}
            value={filters.displayName}
            onChange={(event) =>
              onChoose("displayName", event.target.value as CatalogFilterValues["displayName"])
            }
          >
            <option value="">Either</option>
            <option value="missing">Missing</option>
            <option value="present">Present</option>
          </select>
        </Field>
        {kind === "drug" ? (
          <>
            <Field label="Prescription" htmlFor="catalog-prescription">
              <select
                id="catalog-prescription"
                data-slot="select"
                className={selectClass}
                value={filters.prescription}
                onChange={(event) =>
                  onChoose(
                    "prescription",
                    event.target.value as CatalogFilterValues["prescription"],
                  )
                }
              >
                <option value="">Any</option>
                <option value="yes">Yes</option>
                <option value="no">No</option>
              </select>
            </Field>
            <Field label="Medicine type" htmlFor="catalog-medicine-type">
              <Input
                id="catalog-medicine-type"
                value={filters.medicineType}
                onChange={(event) => onChoose("medicineType", event.target.value)}
              />
            </Field>
          </>
        ) : (
          <Field label="FMCG type" htmlFor="catalog-fmcg-type">
            <Input
              id="catalog-fmcg-type"
              value={filters.fmcgType}
              onChange={(event) => onChoose("fmcgType", event.target.value)}
            />
          </Field>
        )}
        <Field label="Form" htmlFor="catalog-form">
          <Input
            id="catalog-form"
            value={filters.form}
            onChange={(event) => onChoose("form", event.target.value)}
          />
        </Field>
        <Field label="Marketer" htmlFor="catalog-marketer">
          <Input
            id="catalog-marketer"
            value={filters.marketer}
            onChange={(event) => onChoose("marketer", event.target.value)}
          />
        </Field>
        <div className="flex items-end">
          <Button type="button" variant="ghost" disabled={!busy} onClick={onClear}>
            Clear filters
          </Button>
        </div>
      </div>
    </div>
  );
}
