import type { DataTableColumn } from "@medmate/ui";
import { FilterSelect, SearchField } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import type { BlockState, OwnerSort, OwnerStatus, OwnerSummary } from "@/libs/types/pharmacy";
import {
  blockLabel,
  blockTone,
  formatWhen,
  rowName,
  statusLabel,
  statusTone,
} from "@/libs/utils/pharmacy/ownerModel";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchOwners, selectPharmacyList } from "@/store/slices/pharmacies";

const PAGE_SIZE = 25;

const DEFAULTS = {
  q: "",
  status: "" as OwnerStatus | "",
  block: "" as BlockState | "",
  sort: "name" as OwnerSort,
};

const STATUSES: OwnerStatus[] = [
  "incomplete",
  "pending_compliance",
  "pending_admin",
  "approved",
  "rejected",
];

const BLOCKS: BlockState[] = ["clear", "requested", "blocked"];

const columns: DataTableColumn<OwnerSummary>[] = [
  {
    key: "name",
    header: "Name",
    cellClassName: "min-w-[200px]",
    render: (row) => (
      <RecordLink to={`/pharmacies/${row.pharmacyId}`}>{rowName(row.name, row.phone)}</RecordLink>
    ),
  },
  {
    key: "status",
    header: "Status",
    render: (row) => <StatusPill tone={statusTone(row.status)} label={statusLabel(row.status)} />,
  },
  {
    key: "block",
    header: "Block",
    render: (row) => (
      <StatusPill tone={blockTone(row.blockState)} label={blockLabel(row.blockState)} />
    ),
  },
  { key: "city", header: "City", render: (row) => row.city?.trim() || "—" },
  { key: "phone", header: "Phone", cellClassName: "whitespace-nowrap", render: (row) => row.phone },
  {
    key: "added",
    header: "Added",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
  },
];

export function PharmaciesPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectPharmacyList);
  const view = useListView(DEFAULTS, ["sort"]);
  const query = { page: view.page, size: PAGE_SIZE, ...view.filters };
  const reload = useLoad(() => dispatch(fetchOwners(query)), query);

  return (
    <Page title="Pharmacies" sub="Every pharmacy owner account.">
      <ListTable
        noun={["pharmacy", "pharmacies"]}
        state={list}
        arg={query}
        rows={(data) => data.owners}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.pharmacyId}
        rowTo={(row) => `/pharmacies/${row.pharmacyId}`}
        failed="Could not load pharmacy owners"
        empty={{
          title: "No pharmacy owners yet.",
          body: "Pharmacy owner accounts show up here. Staff accounts do not.",
        }}
        onRefresh={reload}
        filters={
          <>
            <SearchField
              label="Search pharmacies"
              hint="Name, city, pharmacy id or phone"
              value={view.filters.q}
              onSearch={(q) => view.set({ q })}
            />
            <FilterSelect
              label="Status"
              value={view.filters.status}
              options={[
                ["", "Any status"],
                ...STATUSES.map((value) => [value, statusLabel(value)] as const),
              ]}
              onChange={(status) => view.set({ status })}
            />
            <FilterSelect
              label="Block state"
              value={view.filters.block}
              options={[
                ["", "Any block state"],
                ...BLOCKS.map((value) => [value, blockLabel(value)] as const),
              ]}
              onChange={(block) => view.set({ block })}
            />
            <FilterSelect
              label="Sort pharmacies"
              value={view.filters.sort}
              options={[
                ["name", "Name"],
                ["newest", "Newest first"],
              ]}
              onChange={(sort) => view.set({ sort })}
            />
          </>
        }
      />
    </Page>
  );
}
