import { Link } from "react-router-dom";
import { Button } from "@medmate/ui";
import { IconPlus } from "@/components/atoms/Icon";
import { FilterSelect, FilterTabs, SearchField } from "@/components/molecules/Filters";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import {
  emptyFilters,
  type CatalogFilters as Filters,
  type CatalogKind,
} from "@/libs/utils/catalog/model";
import { cn } from "@/libs/utils/className";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchCatalog, selectCatalog } from "@/store/slices/catalog";
import { CatalogFilters } from "./components/CatalogFilters/CatalogFilters";
import { catalogColumns, productPath } from "./components/catalogColumns";

const PAGE_SIZES = ["25", "50", "100"];
const DEFAULTS: Record<keyof Filters | "size", string> = { ...emptyFilters, size: "25" };

export function CatalogPage() {
  const editor = useCan()("catalog:act");
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectCatalog);
  const view = useListView(DEFAULTS, ["kind", "size"]);
  const { size: asked, ...filters } = view.filters;
  const kind: CatalogKind = filters.kind === "fmcg" ? "fmcg" : "drug";
  const size = PAGE_SIZES.includes(asked) ? Number(asked) : 25;
  const query = { ...(filters as Filters), kind, page: view.page, size };
  const reload = useLoad(() => dispatch(fetchCatalog(query)), query);
  const missing = list.data?.[kind].missingDisplayName ?? 0;
  const missingOn = filters.displayName === "missing";
  const noun =
    kind === "drug" ? (["drug", "drugs"] as const) : (["FMCG product", "FMCG products"] as const);

  return (
    <Page
      title="Catalogue"
      sub="Every drug and FMCG product that can be ordered."
      actions={
        editor ? (
          <>
            <Button asChild>
              <Link to="/catalog/drugs/new">
                <IconPlus size={16} />
                New drug
              </Link>
            </Button>
            <Button asChild variant="line">
              <Link to="/catalog/fmcg/new">
                <IconPlus size={16} />
                New FMCG
              </Link>
            </Button>
          </>
        ) : null
      }
    >
      <ListTable
        noun={noun}
        state={list}
        arg={query}
        rows={(data) => data[kind].items}
        total={(data) => data[kind].total}
        size={size}
        view={view}
        columns={catalogColumns(kind, editor)}
        rowKey={(row) => row.productId}
        rowTo={editor ? (row) => productPath(kind, row.productId) : undefined}
        failed="Could not load the catalog"
        empty={{
          title: `No ${noun[1]} yet`,
          body: "A product shows here when it is added to the catalogue.",
        }}
        onRefresh={reload}
        tabs={
          <FilterTabs<CatalogKind>
            label="Catalog kind"
            value={kind}
            options={[
              { value: "drug", label: "Drugs", count: list.data?.drug.total },
              { value: "fmcg", label: "FMCG", count: list.data?.fmcg.total },
            ]}
            onChange={(next) => view.set({ kind: next })}
          />
        }
        filters={
          <>
            <SearchField
              label="Search products"
              hint="Name, id or marketer"
              value={filters.q}
              onSearch={(q) => view.set({ q })}
            />
            <CatalogFilters
              kind={kind}
              filters={filters as Filters}
              onChoose={(key, value) => view.set({ [key]: value })}
            />
            <FilterSelect
              label="Rows"
              value={String(size)}
              options={PAGE_SIZES.map((value) => [value, value] as const)}
              onChange={(value) => view.set({ size: value })}
            />
            <button
              type="button"
              aria-pressed={missingOn}
              className={cn(
                "h-9 cursor-pointer self-end rounded-full border px-3 text-[13px] font-semibold focus-visible:shadow-focus focus-visible:outline-none",
                missingOn
                  ? "border-amber bg-amber-bg text-amber-ink"
                  : "border-line-2 bg-paper text-ink-2 hover:bg-wash-2",
              )}
              onClick={() => view.set({ displayName: missingOn ? "" : "missing" })}
            >
              {`Missing display name (${missing})`}
            </button>
          </>
        }
      />
    </Page>
  );
}
