import { useEffect, useRef, useState } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchCatalog, selectCatalog } from "@/store/slices/catalog";
import { Link, useNavigate } from "react-router-dom";
import { Box, Button, DataTable, Input, Text } from "@medmate/ui";
import { IconChevronRight, IconPlus, IconSearch } from "@/components/atoms/Icon";
import {
  emptyFilters,
  type CatalogFilters as CatalogFilterValues,
  type CatalogKind,
  type DrugSummary,
  type FmcgSummary,
} from "@/libs/utils/catalog/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { CatalogFilters } from "./components/CatalogFilters/CatalogFilters";

const textDelayMs = 300;
const pageSizes = [25, 50, 100] as const;

function productPath(kind: CatalogKind, productId: string) {
  return `/catalog/${kind === "drug" ? "drugs" : "fmcg"}/${encodeURIComponent(productId)}`;
}

function qtyText(amount: number | string | null | undefined, unit: string | null | undefined) {
  if (amount == null || amount === "" || !unit) return "";
  const value = Number(amount);
  const shown = Number.isFinite(value) ? String(value) : String(amount);
  return `${shown} ${unit}`;
}

function packLine(row: DrugSummary | FmcgSummary) {
  const pack = row.package?.trim() ?? "";
  const qty = qtyText(row.qtyAmount, row.qtyUnit);
  if (pack && qty) return `${pack} · ${qty}`;
  return pack || qty || "—";
}

function mrpText(mrp: string | number | null | undefined) {
  if (mrp == null || mrp === "") return null;
  const value = Number(mrp);
  if (!Number.isFinite(value)) return String(mrp);
  return `₹${value.toFixed(2)}`;
}

function CatalogPager({
  page,
  size,
  total,
  noun,
  onPage,
  onSize,
}: {
  page: number;
  size: number;
  total: number;
  noun: string;
  onPage: (page: number) => void;
  onSize: (size: number) => void;
}) {
  const pages = Math.max(1, Math.ceil(total / Math.max(size, 1)));
  const from = (page - 1) * size + 1;
  const to = Math.min(page * size, total);
  return (
    <div className="flex flex-col gap-3 border-t border-line bg-wash-2 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
      <Text className="text-[13px] text-muted">
        {`Showing ${from}-${to} of ${total} ${noun} · Page ${page} of ${pages}`}
      </Text>
      <div className="flex flex-wrap items-center gap-2">
        <label className="flex items-center gap-2 text-[13px] text-muted">
          Rows:
          <select
            aria-label="Rows"
            className="rounded-md border border-line-2 bg-paper px-2 py-1 text-[13px] text-ink"
            value={size}
            onChange={(event) => onSize(Number(event.target.value))}
          >
            {pageSizes.map((option) => (
              <option key={option} value={option}>
                {option}
              </option>
            ))}
          </select>
        </label>
        <Button
          type="button"
          size="sm"
          variant="ghost"
          disabled={page <= 1}
          onClick={() => onPage(page - 1)}
        >
          Previous
        </Button>
        <Button
          type="button"
          size="sm"
          variant="ghost"
          disabled={page >= pages}
          onClick={() => onPage(page + 1)}
        >
          Next
        </Button>
      </div>
    </div>
  );
}

export function CatalogPage() {
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(25);
  const [filters, setFilters] = useState<CatalogFilterValues>(emptyFilters);
  const [query, setQuery] = useState("");
  const appliedQuery = useRef(filters.q);
  const dispatch = useAppDispatch();
  const navigate = useNavigate();
  const list = useAppSelector(selectCatalog);
  const kind: CatalogKind = filters.kind === "fmcg" ? "fmcg" : "drug";

  useEffect(() => {
    void dispatch(fetchCatalog({ page, size, ...filters, kind }));
  }, [dispatch, filters, kind, page, size]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (appliedQuery.current === query) return;
      appliedQuery.current = query;
      setFilters((current) => ({ ...current, q: query }));
      setPage(1);
    }, textDelayMs);
    return () => window.clearTimeout(timer);
  }, [query]);

  function choose<Key extends keyof CatalogFilterValues>(
    key: Key,
    value: CatalogFilterValues[Key],
  ) {
    setFilters((current) => ({ ...current, [key]: value }));
    setPage(1);
  }

  function clearAdvanced() {
    setFilters((current) => ({
      ...current,
      displayName: "",
      prescription: "",
      form: "",
      medicineType: "",
      fmcgType: "",
      marketer: "",
    }));
    setPage(1);
  }

  const drugs = list.data?.drug.items ?? [];
  const fmcg = list.data?.fmcg.items ?? [];
  const drugTotal = list.data?.drug.total ?? 0;
  const fmcgTotal = list.data?.fmcg.total ?? 0;
  const pageData = kind === "drug" ? list.data?.drug : list.data?.fmcg;
  const rows = kind === "drug" ? drugs : fmcg;
  const total = kind === "drug" ? drugTotal : fmcgTotal;
  const missing = pageData?.missingDisplayName ?? 0;
  const missingOn = filters.displayName === "missing";

  return (
    <Box className="flex flex-col gap-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <div
          className="flex items-end gap-5 border-b border-line"
          role="tablist"
          aria-label="Catalog kind"
        >
          {(
            [
              ["drug", "Drugs", drugTotal],
              ["fmcg", "FMCG", fmcgTotal],
            ] as const
          ).map(([value, label, count]) => {
            const selected = kind === value;
            return (
              <button
                key={value}
                type="button"
                role="tab"
                aria-selected={selected}
                className={
                  selected
                    ? "-mb-px cursor-pointer border-b-2 border-mid pb-2 text-[14px] font-bold text-dark"
                    : "cursor-pointer border-b-2 border-transparent pb-2 text-[14px] font-bold text-muted hover:text-dark"
                }
                onClick={() => choose("kind", value)}
              >
                {label}{" "}
                <span className="ml-1 rounded-full bg-wash px-1.5 py-0.5 text-[11px] tabular-nums text-mid">
                  {count}
                </span>
              </button>
            );
          })}
        </div>
        <div className="flex flex-wrap gap-2">
          <Button asChild variant="secondary">
            <Link to="/catalog/fmcg/new">
              <IconPlus size={16} />
              New FMCG
            </Link>
          </Button>
          <Button asChild>
            <Link to="/catalog/drugs/new">
              <IconPlus size={16} />
              New drug
            </Link>
          </Button>
        </div>
      </div>

      <search className="flex flex-col gap-2 lg:flex-row lg:items-center">
        <div className="relative min-w-0 flex-1">
          <span className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-faint">
            <IconSearch size={16} />
          </span>
          <Input
            id="catalog-text"
            aria-label="Text"
            value={query}
            autoCorrect="off"
            autoCapitalize="none"
            spellCheck={false}
            placeholder="Search name, id, or marketer"
            className="pl-9"
            onChange={(event) => setQuery(event.target.value)}
          />
        </div>
        <button
          type="button"
          aria-pressed={missingOn}
          className={
            missingOn
              ? "inline-flex cursor-pointer items-center gap-2 rounded-full border border-amber bg-amber-bg px-3 py-1.5 text-[13px] font-semibold text-amber"
              : "inline-flex cursor-pointer items-center gap-2 rounded-full border border-line-2 bg-paper px-3 py-1.5 text-[13px] font-semibold text-ink-2 hover:bg-wash-2"
          }
          onClick={() => choose("displayName", missingOn ? "" : "missing")}
        >
          <span aria-hidden className="size-1.5 rounded-full bg-amber" />
          {`Missing display name (${missing})`}
        </button>
      </search>
      <CatalogFilters kind={kind} filters={filters} onChoose={choose} onClear={clearAdvanced} />

      {list.status === "failed" ? (
        <Text className="text-[13.5px] font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load the catalog")}
        </Text>
      ) : null}
      {awaitingData(list) ? (
        <Text className="text-[13.5px] text-muted">Loading catalog</Text>
      ) : null}

      {!awaitingData(list) && list.status !== "failed" ? (
        <DataTable
          className="rounded-xl"
          rows={rows}
          rowKey={(row) => row.productId}
          empty={kind === "drug" ? "No drugs match." : "No FMCG products match."}
          onRowActivate={(row) => navigate(productPath(kind, row.productId))}
          columns={[
            {
              key: "id",
              header: "ID",
              cellClassName: "whitespace-nowrap font-medium text-muted",
              render: (row) => row.productId,
            },
            {
              key: "product",
              header: "Product & display name",
              render: (row) => {
                const name = row.productName || row.productId;
                return (
                  <Link
                    to={productPath(kind, row.productId)}
                    aria-label={name}
                    className="block min-w-[180px] outline-none focus-visible:shadow-focus"
                  >
                    <span className="block text-[13.5px] font-bold text-dark">{name}</span>
                    {row.displayName ? (
                      <span className="mt-0.5 block text-[12px] text-muted">{row.displayName}</span>
                    ) : (
                      <span className="mt-0.5 flex items-center gap-1.5 text-[12px] font-medium text-amber">
                        <span aria-hidden className="size-1.5 rounded-full bg-amber" />
                        Missing display name
                      </span>
                    )}
                  </Link>
                );
              },
            },
            kind === "drug"
              ? {
                  key: "rx",
                  header: "Rx & type",
                  render: (row) => {
                    const drug = row as DrugSummary;
                    return (
                      <span className="flex flex-wrap items-center gap-1.5">
                        <span
                          className={
                            drug.prescriptionRequired
                              ? "rounded-full bg-blue-bg px-2 py-0.5 text-[11px] font-bold text-blue"
                              : "rounded-full bg-wash px-2 py-0.5 text-[11px] font-bold text-mid"
                          }
                        >
                          {drug.prescriptionRequired ? "Rx" : "OTC"}
                        </span>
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
              header: "Form & pack",
              render: (row) => (
                <span className="block min-w-[110px]">
                  <span className="block text-[13px] text-ink">{row.productForm || "—"}</span>
                  <span className="mt-0.5 block text-[12px] text-muted">{packLine(row)}</span>
                </span>
              ),
            },
            {
              key: "marketer",
              header: "Marketer",
              render: (row) => row.marketerName || "—",
            },
            {
              key: "mrp",
              header: "MRP",
              align: "right",
              render: (row) => {
                const price = mrpText(row.mrp);
                return price ? (
                  <span className="font-bold tabular-nums text-dark">{price}</span>
                ) : (
                  <span className="font-semibold text-rose">Missing MRP</span>
                );
              },
            },
            {
              key: "open",
              header: "",
              align: "right",
              render: () => (
                <span className="inline-flex text-faint">
                  <IconChevronRight size={16} />
                </span>
              ),
            },
          ]}
          footer={
            total > 0 ? (
              <tr>
                <td colSpan={7} className="p-0">
                  <CatalogPager
                    page={pageData?.page ?? page}
                    size={pageData?.size ?? size}
                    total={total}
                    noun={kind === "drug" ? "drugs" : "FMCG"}
                    onPage={setPage}
                    onSize={(next) => {
                      setSize(next);
                      setPage(1);
                    }}
                  />
                </td>
              </tr>
            ) : null
          }
        />
      ) : null}
    </Box>
  );
}
