import type { DataTableColumn } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterSelect, FilterTabs } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import {
  contactLine,
  formatWhen,
  formLabel,
  siteLabel,
  statusLabel,
  statusTone,
  type LeadFilters,
  type LeadSummary,
} from "@/libs/utils/leads/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchLeads, selectLeads } from "@/store/slices/leads";

const PAGE_SIZE = 25;

type Status = LeadFilters["status"] | "all";

const TABS: { value: Status; label: string }[] = [
  { value: "new", label: "New" },
  { value: "contacted", label: "Contacted" },
  { value: "all", label: "All" },
];

const SITES = [
  ["", "All"],
  ["nammamedmate", "Namma MedMate"],
  ["medmatepharmacy", "MedMate Pharmacy"],
] as const;

const FORMS = [
  ["", "All"],
  ["contact", "Contact"],
  ["demo", "Demo"],
  ["early-access", "Early access"],
  ["pharmacy-partner", "Pharmacy partner"],
] as const;

const columns: DataTableColumn<LeadSummary>[] = [
  {
    key: "name",
    header: "Name",
    render: (row) => (
      <>
        <RecordLink to={`/leads/${row.id}`}>{row.name}</RecordLink>
        <span className="block text-[12.5px] text-muted">{contactLine(row)}</span>
      </>
    ),
  },
  { key: "form", header: "Form", render: (row) => formLabel(row.type) },
  { key: "site", header: "Site", render: (row) => siteLabel(row.site) },
  {
    key: "status",
    header: "Status",
    render: (row) => <StatusPill tone={statusTone(row.status)} label={statusLabel(row.status)} />,
  },
  {
    key: "age",
    header: "Waiting for",
    render: (row) => (row.status === "new" ? <Age since={row.createdAt} /> : "—"),
  },
  {
    key: "received",
    header: "Received",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
  },
];

export function LeadsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectLeads);
  const view = useListView({ status: "new" as Status, site: "", type: "" }, ["status"]);
  const { status, site, type } = view.filters;
  const query = {
    page: view.page,
    size: PAGE_SIZE,
    status: status === "all" ? "" : status,
    site,
    type,
  };
  const reload = useLoad(() => dispatch(fetchLeads(query)), query, QUEUE_REFRESH);

  return (
    <Page title="Leads" sub="Requests from the website forms. Contact each new one.">
      <ListTable
        noun={["lead", "leads"]}
        state={list}
        arg={query}
        rows={(data) => data.leads}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        rowTo={(row) => `/leads/${row.id}`}
        failed="Could not load leads"
        empty={
          status === "new"
            ? {
                title: "No new leads",
                body: "Every lead is contacted. A new website request shows here.",
              }
            : { title: "No leads here", body: "Choose another status to see more." }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Lead status"
            value={status}
            options={TABS}
            onChange={(next) => view.set({ status: next })}
          />
        }
        filters={
          <>
            <FilterSelect
              label="Site"
              value={site}
              options={SITES}
              onChange={(next) => view.set({ site: next })}
            />
            <FilterSelect
              label="Form"
              value={type}
              options={FORMS}
              onChange={(next) => view.set({ type: next })}
            />
          </>
        }
      />
    </Page>
  );
}
