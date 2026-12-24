import { FilterSelect, SearchField } from "@/components/molecules/Filters";
import type {
  CatalogFilters as CatalogFilterValues,
  CatalogKind,
} from "@/libs/utils/catalog/model";

type TextKey = "form" | "medicineType" | "fmcgType" | "marketer";

const DRUG_TEXT: [TextKey, string, string][] = [
  ["medicineType", "Medicine type", "For example allopathy"],
  ["form", "Form", "For example Tablet"],
  ["marketer", "Marketer", "Company name"],
];
const FMCG_TEXT: [TextKey, string, string][] = [
  ["fmcgType", "FMCG type", "For example Soap"],
  ["form", "Form", "For example Bar"],
  ["marketer", "Marketer", "Company name"],
];

export function CatalogFilters({
  kind,
  filters,
  onChoose,
}: {
  kind: CatalogKind;
  filters: CatalogFilterValues;
  onChoose: <Key extends keyof CatalogFilterValues>(
    key: Key,
    value: CatalogFilterValues[Key],
  ) => void;
}) {
  return (
    <>
      <FilterSelect
        label="Display name"
        value={filters.displayName}
        options={[
          ["", "Either"],
          ["missing", "Missing"],
          ["present", "Present"],
        ]}
        onChange={(value) => onChoose("displayName", value)}
      />
      {kind === "drug" ? (
        <FilterSelect
          label="Prescription"
          value={filters.prescription}
          options={[
            ["", "Any"],
            ["yes", "Yes"],
            ["no", "No"],
          ]}
          onChange={(value) => onChoose("prescription", value)}
        />
      ) : null}
      {(kind === "drug" ? DRUG_TEXT : FMCG_TEXT).map(([key, label, hint]) => (
        <SearchField
          key={key}
          label={label}
          hint={hint}
          value={filters[key]}
          onSearch={(value) => onChoose(key, value)}
        />
      ))}
    </>
  );
}
