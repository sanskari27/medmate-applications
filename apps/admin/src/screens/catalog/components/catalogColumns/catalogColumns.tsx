import type { DataTableColumn } from "@medmate/ui";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import type { CatalogKind, DrugSummary, FmcgSummary } from "@/libs/utils/catalog/model";
import { rupees } from "@/libs/utils/rupees";

type Row = DrugSummary | FmcgSummary;

export function productPath(kind: CatalogKind, productId: string) {
  return `/catalog/${kind === "drug" ? "drugs" : "fmcg"}/${encodeURIComponent(productId)}`;
}

function qtyText(amount: number | string | null | undefined, unit: string | null | undefined) {
  if (amount == null || amount === "" || !unit) return "";
  const value = Number(amount);
  const shown = Number.isFinite(value) ? String(value) : String(amount);
  return `${shown} ${unit}`;
}

function packLine(row: Row) {
  const pack = row.package?.trim() ?? "";
  const qty = qtyText(row.qtyAmount, row.qtyUnit);
  if (pack && qty) return `${pack} · ${qty}`;
  return pack || qty || "—";
}

function mrpText(mrp: string | number | null | undefined) {
  if (mrp == null || mrp === "") return null;
  const value = Number(mrp);
  if (!Number.isFinite(value)) return String(mrp);
  return rupees(value.toFixed(2));
}

export function catalogColumns(kind: CatalogKind, editor: boolean): DataTableColumn<Row>[] {
  return [
    {
      key: "product",
      header: "Product and display name",
      render: (row) => {
        const name = row.productName || row.productId;
        return (
          <span className="block min-w-[180px]">
            {editor ? (
              <RecordLink to={productPath(kind, row.productId)} aria-label={name}>
                {name}
              </RecordLink>
            ) : (
              <span className="font-semibold text-ink">{name}</span>
            )}
            <span
              className={`mt-0.5 block text-[12.5px] ${row.displayName ? "text-muted" : "font-medium text-amber-ink"}`}
            >
              {row.displayName || "Missing display name"}
            </span>
          </span>
        );
      },
    },
    {
      key: "id",
      header: "ID",
      cellClassName: "whitespace-nowrap text-muted",
      render: (row) => row.productId,
    },
    kind === "drug"
      ? {
          key: "rx",
          header: "Rx and type",
          render: (row) => {
            const drug = row as DrugSummary;
            return (
              <span className="flex flex-wrap items-center gap-1.5">
                <StatusPill
                  tone={drug.prescriptionRequired ? "info" : "quiet"}
                  label={drug.prescriptionRequired ? "Rx" : "OTC"}
                />
                <span className="text-[12.5px] text-muted">{drug.medicineType || "—"}</span>
              </span>
            );
          },
        }
      : {
          key: "type",
          header: "Type",
          render: (row) => (row as FmcgSummary).type || "—",
        },
    {
      key: "pack",
      header: "Form and pack",
      render: (row) => (
        <span className="block min-w-[110px]">
          <span className="block text-ink">{row.productForm || "—"}</span>
          <span className="mt-0.5 block text-[12.5px] text-muted">{packLine(row)}</span>
        </span>
      ),
    },
    { key: "marketer", header: "Marketer", render: (row) => row.marketerName || "—" },
    {
      key: "mrp",
      header: "MRP",
      align: "right",
      cellClassName: "whitespace-nowrap",
      render: (row) => {
        const price = mrpText(row.mrp);
        return price ? (
          <span className="font-semibold tabular-nums text-ink">{price}</span>
        ) : (
          <span className="font-semibold text-rose-ink">Missing MRP</span>
        );
      },
    },
  ];
}
